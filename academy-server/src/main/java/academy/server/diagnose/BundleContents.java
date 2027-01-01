package academy.server.diagnose;

import academy.core.event.BugResult;
import academy.core.event.EventJson;
import academy.core.event.TestFinished;
import academy.core.log.DiagnosticZip.Entry;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Picks and masks the files of a bundle, in memory, from the allowed folders only: the academy home's logs and
 * progress log, four launcher files in the clone's target folder, an environment report, and for a grade dispute the
 * newest verdicts and, after the person says yes, their exercise files.
 */
final class BundleContents {

    /** The most one exercise file may hold: a hand-written test class is a few KB. */
    static final long EXERCISE_FILE_CAP = 200 * 1024;
    /** The most all exercise files together may hold, so the bundle stays small enough to send by email. */
    static final long EXERCISE_TOTAL_CAP = 2 * 1024 * 1024;
    /** How much of the end of each launcher file goes in: the last run is at the end. */
    static final long LAUNCHER_PART = 1024 * 1024;
    /** How many of the newest progress log lines go in. */
    static final int EVENTS_TAIL = 200;

    static final List<String> LOG_FILES = List.of("kalinka.log", "kalinka.1.log", "kalinka.2.log", "kalinka.3.log",
            "kalinka.4.log");
    static final List<String> LAUNCHER_FILES = List.of("academy-launcher.log", "academy-build.log",
            "academy-self-test-maven.log", "academy-server.log");
    static final String EVENTS = "events.jsonl";
    static final String SKIPPED_OUTSIDE = "skipped: outside allowed folders: ";
    static final String SKIPPED_LARGE = "skipped: larger than 200 KB: ";
    static final String SKIPPED_FULL = "skipped: the 2 MB for exercise files is used up: ";
    static final String CUT = "[cut: the bundle holds only the last 1 MB of this file]";

    // The newest progress log lines, the newest failing run and the newest run of each item.
    private record Events(List<String> tail, Optional<String> lastFailing, Map<String, TestFinished> newest) {
    }

    private final Path home;
    private final Path clone;
    private final Masker masker;
    private final EnvironmentReport environment;
    private final LearnerQuestion question;
    private final Consumer<String> console;

    BundleContents(Path home, Path clone, Masker masker, EnvironmentReport environment, LearnerQuestion question,
                   Consumer<String> console) {
        this.home = home;
        this.clone = clone;
        this.masker = masker;
        this.environment = environment;
        this.question = question;
        this.console = console;
    }

    /** The masked files of a bundle of this kind; a file that cannot be read stops it all with BundleFailed. */
    List<Entry> collect(BundleKind kind) {
        List<Entry> entries = new ArrayList<>(logFiles());
        Events events = events();
        entries.add(entry("events/events-tail.jsonl", lines(events.tail())));
        events.lastFailing()
                .ifPresent(line -> entries.add(entry("events/last-failing-run.jsonl", lines(List.of(line)))));
        entries.addAll(launcherFiles());
        entries.add(entry("environment.txt", environment.text()));
        if (kind == BundleKind.GRADE) {
            entries.add(entry("verdicts.txt", verdicts(events.newest())));
            entries.addAll(exerciseFiles());
        }
        return entries;
    }

    private List<Entry> logFiles() {
        AllowedRoot logs = AllowedRoot.under(home, masker, "logs");
        List<Entry> entries = new ArrayList<>();
        for (String name : LOG_FILES) {
            readable(logs, logs.folder().resolve(name), "logs/" + name)
                    .ifPresent(real -> entries.add(entry("logs/" + name, logs.read(real, Long.MAX_VALUE).text())));
        }
        return entries;
    }

    private Events events() {
        AllowedRoot homeRoot = AllowedRoot.under(home, masker);
        Optional<Path> real = readable(homeRoot, homeRoot.folder().resolve(EVENTS), EVENTS);
        if (real.isEmpty()) {
            return new Events(List.of(), Optional.empty(), Map.of());
        }
        List<String> lines = homeRoot.read(real.get(), Long.MAX_VALUE).text().lines()
                .filter(line -> !line.isBlank())
                .toList();
        Optional<String> lastFailing = Optional.empty();
        Map<String, TestFinished> newest = new TreeMap<>();
        for (String line : lines) {
            if (EventJson.parse(line) instanceof EventJson.Parsed.Valid(TestFinished finished)) {
                newest.put(finished.item(), finished);
                lastFailing = finished.status().equals("PASSED") ? lastFailing : Optional.of(line);
            }
        }
        return new Events(lines.subList(Math.max(0, lines.size() - EVENTS_TAIL), lines.size()), lastFailing, newest);
    }

    private List<Entry> launcherFiles() {
        AllowedRoot target = AllowedRoot.under(clone, masker, "target");
        List<Entry> entries = new ArrayList<>();
        for (String name : LAUNCHER_FILES) {
            readable(target, target.folder().resolve(name), "launcher/" + name).ifPresent(real -> {
                AllowedRoot.FileText part = target.read(real, LAUNCHER_PART);
                String text = part.cut() ? CUT + System.lineSeparator() + part.text() : part.text();
                entries.add(entry("launcher/" + name, text));
            });
        }
        return entries;
    }

    // For each item, the bug verdicts of its newest run; never a hint.
    private static String verdicts(Map<String, TestFinished> newest) {
        if (newest.isEmpty()) {
            return "no test run recorded yet" + System.lineSeparator();
        }
        StringBuilder text = new StringBuilder();
        for (TestFinished finished : newest.values()) {
            text.append(finished.item()).append(": ").append(finished.status()).append(System.lineSeparator());
            for (BugResult bug : finished.bugs()) {
                text.append("  ").append(bug.id()).append(' ').append(bug.verdict())
                        .append(bug.hidden() ? " (hidden)" : "").append(System.lineSeparator());
            }
        }
        return text.toString();
    }

    private List<Entry> exerciseFiles() {
        List<Entry> entries = new ArrayList<>();
        long total = 0;
        for (Path course : courseFolders()) {
            String courseName = course.getFileName().toString();
            AllowedRoot tests = AllowedRoot.under(clone, masker, "courses", courseName, "src", "test", "java");
            if (!Files.isDirectory(tests.folder())
                    || !question.ask("Add your exercise files from " + masker.mask(tests.folder().toString())
                            + " to the bundle? [y/N]", console)) {
                continue;
            }
            for (Path file : javaFiles(tests.folder())) {
                String name = "exercises/" + courseName + "/" + slashes(tests.folder().relativize(file));
                Optional<Path> real = readable(tests, file, name);
                if (real.isEmpty()) {
                    continue;
                }
                long size = tests.size(real.get());
                if (size > EXERCISE_FILE_CAP) {
                    skip(SKIPPED_LARGE + name);
                } else if (total + size > EXERCISE_TOTAL_CAP) {
                    skip(SKIPPED_FULL + name);
                } else {
                    total += size;
                    entries.add(entry(name, tests.read(real.get(), EXERCISE_FILE_CAP).text()));
                }
            }
        }
        return entries;
    }

    private List<Path> courseFolders() {
        Path courses = clone.resolve("courses");
        if (!Files.isDirectory(courses)) {
            return List.of();
        }
        try (DirectoryStream<Path> folders = Files.newDirectoryStream(courses, Files::isDirectory)) {
            List<Path> found = new ArrayList<>();
            folders.forEach(found::add);
            return found.stream().sorted().toList();
        } catch (IOException unreadable) {
            throw new BundleFailed("could not list " + masker.mask(courses.toString()) + " ("
                    + unreadable.getClass().getSimpleName() + "); check that the folder can be read, then run the"
                    + " command again.", unreadable);
        }
    }

    private List<Path> javaFiles(Path folder) {
        try (Stream<Path> paths = Files.walk(folder)) {
            return paths.filter(path -> path.getFileName().toString().endsWith(".java"))
                    .filter(path -> !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
                    .sorted()
                    .toList();
        } catch (IOException | UncheckedIOException unreadable) {
            throw new BundleFailed("could not list the files in " + masker.mask(folder.toString()) + " ("
                    + unreadable.getClass().getSimpleName() + "); check that the folder can be read, then run the"
                    + " command again.", unreadable);
        }
    }

    // The real path of a file that is there and inside its root; a file outside is named on the console.
    private Optional<Path> readable(AllowedRoot root, Path candidate, String name) {
        if (!Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }
        Optional<Path> real = root.realPathOf(candidate);
        if (real.isEmpty()) {
            skip(SKIPPED_OUTSIDE + name);
        }
        return real;
    }

    private void skip(String line) {
        console.accept(masker.mask(line));
    }

    // Masked like the text; then every character a zip entry name may not hold becomes "_".
    private Entry entry(String name, String text) {
        String masked = Stream.of(masker.mask(name).split("/"))
                .map(part -> part.replaceAll("[^A-Za-z0-9._-]", "_"))
                .map(part -> part.startsWith(".") ? "_" + part : part)
                .collect(Collectors.joining("/"));
        return new Entry(masked, masker.mask(text));
    }

    private static String slashes(Path relative) {
        return relative.toString().replace('\\', '/');
    }

    private static String lines(List<String> lines) {
        return lines.stream().map(line -> line + System.lineSeparator()).collect(Collectors.joining());
    }
}

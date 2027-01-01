package academy.testkit;

import academy.testkit.DocsChecker.Finding;
import academy.testkit.LessonContractCheck.CatalogRow;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The lesson ID checks over one course folder: every {@code @Lesson} value is an item of its
 * lesson (TEST-CONDITION-CONTENT-02), every ID is defined once (TEST-CONDITION-CONTENT-03), and no
 * ID that was on main disappears without an alias (TEST-CONDITION-CONTENT-04). It reads files and
 * never changes a lesson.
 */
final class LessonIds {

    private final Path course;
    private final Ledger published;
    private final List<FrontMatter> lessons;

    LessonIds(Path course, Ledger published) {
        this.course = course;
        this.published = published;
        this.lessons = lessonFiles(course).stream().map(FrontMatter::read).toList();
    }

    /**
     * TEST-CONDITION-CONTENT-02: each {@code @Lesson} value in a lesson's code folder is an item of that
     * lesson.
     */
    List<Finding> lessonValuesAreItems() {
        List<Finding> findings = new ArrayList<>();
        for (FrontMatter lesson : lessons) {
            Set<String> items = new LinkedHashSet<>(lesson.items().stream().map(FrontMatter.Item::id).toList());
            List<TestSource.Method> tests = lesson.text("code").map(code -> TestSource.methods(course.resolve(code)))
                    .orElse(List.of());
            for (TestSource.Method test : tests) {
                String lessonId = lesson.text("id").orElse("this lesson");
                test.lesson().filter(value -> !items.contains(value)).ifPresent(value -> findings.add(
                        new Finding("TEST-CONDITION-CONTENT-02", value, where(test.file(), test.line())
                                + ": @Lesson(\"" + value + "\") names no item of " + lessonId
                                + ". Fix the ID or add the item.")));
            }
        }
        return List.copyOf(findings);
    }

    /** TEST-CONDITION-CONTENT-03: lesson, item and bug IDs are each defined once in the course. */
    List<Finding> idsAreUnique() {
        Map<String, String> defined = new LinkedHashMap<>();
        List<Finding> findings = new ArrayList<>();
        for (FrontMatter lesson : lessons) {
            List<String> ids = new ArrayList<>(lesson.text("id").stream().toList());
            ids.addAll(lesson.items().stream().map(FrontMatter.Item::id).toList());
            for (String id : ids) {
                define(defined, id, where(lesson.file(), lesson.lineOf(id))).ifPresent(findings::add);
            }
        }
        for (CatalogRow row : LessonContractCheck.catalog(course)) {
            String where = "authoring/planted-bug-catalog.md line " + row.line();
            define(defined, row.bug(), where).ifPresent(findings::add);
        }
        return List.copyOf(findings);
    }

    /**
     * TEST-CONDITION-CONTENT-04: every published ID is still a lesson or item ID, or an alias; every ID is
     * published.
     */
    List<Finding> publishedIdsRemain() {
        Set<String> current = new LinkedHashSet<>();
        Set<String> aliases = new LinkedHashSet<>();
        for (FrontMatter lesson : lessons) {
            lesson.text("id").ifPresent(current::add);
            lesson.items().forEach(item -> {
                current.add(item.id());
                aliases.addAll(item.aliases());
            });
        }
        Set<String> listed = new LinkedHashSet<>();
        List<Finding> findings = new ArrayList<>();
        for (Ledger.Entry entry : published.entries()) {
            String id = entry.word(0);
            listed.add(id);
            if (!current.contains(id) && !aliases.contains(id)) {
                findings.add(new Finding("TEST-CONDITION-CONTENT-04", id, published.file().getFileName() + " line "
                        + entry.line() + ": " + id + " was on main and no lesson lists it now. List it under "
                        + "aliases: of the item that replaces it, so recorded progress still maps."));
            }
        }
        for (String id : current) {
            if (!listed.contains(id)) {
                findings.add(new Finding("TEST-CONDITION-CONTENT-04", id, id + " is not in "
                        + published.file().getFileName() + ". Add it there in its own change."));
            }
        }
        return List.copyOf(findings);
    }

    private static Optional<Finding> define(Map<String, String> defined, String id, String where) {
        if (!defined.containsKey(id)) {
            defined.put(id, where);
            return Optional.empty();
        }
        return Optional.of(new Finding("TEST-CONDITION-CONTENT-03", id, defined.get(id) + ": " + id
                + " is defined more than once in the course. Give each one its own ID."));
    }

    private String where(Path file, int line) {
        return course.relativize(file).toString().replace('\\', '/') + " line " + line;
    }

    private static List<Path> lessonFiles(Path course) {
        try (Stream<Path> files = Files.list(course.resolve("lessons"))) {
            return files.filter(file -> file.getFileName().toString().endsWith(".md")).sorted().toList();
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot list the lessons of " + course, unreadable);
        }
    }
}

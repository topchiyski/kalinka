package academy.server.ide;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Finds the IDE programs on this computer, in this order: a running IDE first, the one started last first;
 * then the usual install places. It only reads: a program comes from the process list or an install place, never
 * from a request. It uses only the rows a real click proved, unless it was made to try unclicked programs.
 */
final class IdeFinder {

    private final List<ProgramEntry> entries;
    private final OperatingSystem system;
    private final Supplier<List<RunningProgram>> runningPrograms;
    private final InstallRoots roots;

    /** A finder that uses only the rows of {@code system} that a real click proved. */
    IdeFinder(List<ProgramEntry> table, OperatingSystem system, Supplier<List<RunningProgram>> runningPrograms,
              InstallRoots roots) {
        this(rowsOf(table, system).filter(ProgramEntry::proved).toList(), runningPrograms, roots, system);
    }

    private IdeFinder(List<ProgramEntry> usableRows, Supplier<List<RunningProgram>> runningPrograms, InstallRoots roots,
                      OperatingSystem system) {
        this.entries = usableRows;
        this.system = system;
        this.runningPrograms = runningPrograms;
        this.roots = roots;
    }

    /** A finder that also uses the rows no real click has proved yet, for the click that proves them. */
    static IdeFinder withUnclickedPrograms(List<ProgramEntry> table, OperatingSystem system,
                                           Supplier<List<RunningProgram>> runningPrograms, InstallRoots roots) {
        return new IdeFinder(rowsOf(table, system).toList(), runningPrograms, roots, system);
    }

    /** The IDE to open a file in: the first one found, of the named IDE only when the request names one. */
    Optional<FoundIde> choose(Optional<Ide> named) {
        return found().stream().filter(found -> named.isEmpty() || named.get() == found.ide()).findFirst();
    }

    /** Every IDE program found now: the running ones, the one started last first, then the installed ones. */
    List<FoundIde> found() {
        List<FoundIde> found = new ArrayList<>(running());
        Set<Path> alreadyFound = new HashSet<>();
        found.forEach(running -> alreadyFound.add(running.program()));
        for (FoundIde installed : installed()) {
            if (alreadyFound.add(installed.program())) {
                found.add(installed);
            }
        }
        return found;
    }

    private static Stream<ProgramEntry> rowsOf(List<ProgramEntry> table, OperatingSystem system) {
        return table.stream().filter(entry -> entry.system() == system);
    }

    private List<FoundIde> running() {
        Map<Path, Instant> firstStarts = new LinkedHashMap<>();
        Map<Path, Ide> ides = new LinkedHashMap<>();
        for (RunningProgram process : runningPrograms.get()) {
            Optional<ProgramEntry> entry = entryRunning(process.program());
            Optional<Path> program = entry.flatMap(known -> realPath(process.program())
                    .filter(real -> countsAsRunning(known, real)));
            if (program.isPresent()) {
                // An IDE runs as many processes of one program; the first to start is the IDE itself.
                firstStarts.merge(program.get(), process.started(), (one, other) -> one.isBefore(other) ? one : other);
                ides.put(program.get(), entry.get().ide());
            }
        }
        return firstStarts.keySet().stream()
                .sorted(Comparator.comparing(firstStarts::get).reversed())
                .map(program -> new FoundIde(ides.get(program), program, true))
                .toList();
    }

    private Optional<ProgramEntry> entryRunning(Path program) {
        Path fileName = program.getFileName();
        if (fileName == null) {
            return Optional.empty();
        }
        return entries.stream()
                .filter(entry -> system.sameProgramName(entry.programName(), fileName.toString()))
                .findFirst();
    }

    private boolean countsAsRunning(ProgramEntry entry, Path program) {
        // On macOS and Linux many programs share a name such as "code" or "Electron", so a running program is the
        // IDE only when it lies in one of its row's install places. Windows keeps matching by the name alone.
        return system == OperatingSystem.WINDOWS || installedPrograms(entry).contains(program);
    }

    private List<FoundIde> installed() {
        List<FoundIde> installed = new ArrayList<>();
        for (ProgramEntry entry : entries) {
            installedPrograms(entry).forEach(program -> installed.add(new FoundIde(entry.ide(), program, false)));
        }
        return installed;
    }

    private List<Path> installedPrograms(ProgramEntry entry) {
        List<Path> programs = new ArrayList<>();
        for (InstallPlace place : entry.places()) {
            for (Path program : roots.folder(place.root()).map(place::programsUnder).orElse(List.of())) {
                realPath(program).ifPresent(programs::add);
            }
        }
        return programs;
    }

    private static Optional<Path> realPath(Path program) {
        try {
            return Optional.of(program.toRealPath());
        } catch (IOException gone) {
            // A program removed or unreadable since the scan is not one this server can start.
            return Optional.empty();
        }
    }
}

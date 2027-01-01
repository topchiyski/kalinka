package academy.server.ide;

import academy.server.catalog.LessonCatalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The finder against fake process lists and fake install folders, for each operating system's table. */
class IdeFinderTest {

    private static final Instant NINE = Instant.parse("2026-12-13T09:00:00Z");
    private static final List<OperatingSystem> MAC_AND_LINUX = List.of(OperatingSystem.MAC, OperatingSystem.LINUX);
    // Rows no click has proved: Visual Studio Code as "code" in the home folder, on macOS and on Linux.
    private static final List<ProgramEntry> UNPROVED_ROWS = List.of(unprovedRow(OperatingSystem.MAC),
            unprovedRow(OperatingSystem.LINUX));

    @TempDir
    Path computer;

    Path programFiles;
    Path localAppData;
    InstallRoots roots;

    @BeforeEach
    void installFolders() {
        programFiles = computer.resolve("Program Files");
        localAppData = computer.resolve("AppData/Local");
        roots = new InstallRoots(Map.of("ProgramFiles", programFiles, "LOCALAPPDATA", localAppData));
    }

    @Test
    void aRunningIdeComesBeforeAnInstalledOne() throws IOException {
        installIntellij("IntelliJ IDEA 2026.3.1");
        Path visualStudioCode = installVisualStudioCode();

        Optional<FoundIde> chosen = finder(OperatingSystem.WINDOWS, running(visualStudioCode, NINE))
                .choose(Optional.empty());

        assertThat(chosen).hasValueSatisfying(found -> {
            assertThat(found.ide()).as("the IDE chosen").isEqualTo(Ide.VSCODE);
            assertThat(found.running()).as("the chosen IDE is running").isTrue();
        });
    }

    @Test
    void whenBothIdesRunTheOneStartedLastIsChosen() throws IOException {
        Path intellij = installIntellij("IntelliJ IDEA 2026.3.1");
        Path visualStudioCode = installVisualStudioCode();
        List<RunningProgram> processes = List.of(new RunningProgram(intellij, NINE.plusSeconds(60)),
                new RunningProgram(visualStudioCode, NINE));

        Optional<FoundIde> chosen = finder(OperatingSystem.WINDOWS, processes).choose(Optional.empty());

        assertThat(chosen).map(FoundIde::ide).hasValue(Ide.INTELLIJ);
    }

    @Test
    void anIdeRunningAsManyProcessesCountsFromItsFirstProcess() throws IOException {
        Path intellij = installIntellij("IntelliJ IDEA 2026.3.1");
        Path visualStudioCode = installVisualStudioCode();
        // Visual Studio Code keeps starting helper processes of the same program long after the IDE started.
        List<RunningProgram> processes = List.of(new RunningProgram(visualStudioCode, NINE),
                new RunningProgram(intellij, NINE.plusSeconds(60)),
                new RunningProgram(visualStudioCode, NINE.plusSeconds(120)));

        Optional<FoundIde> chosen = finder(OperatingSystem.WINDOWS, processes).choose(Optional.empty());

        assertThat(chosen).map(FoundIde::ide).hasValue(Ide.INTELLIJ);
    }

    @Test
    void aNamedIdeIsLookedForAlone() throws IOException {
        Path intellij = installIntellij("IntelliJ IDEA 2026.3.1").toRealPath();
        Path visualStudioCode = installVisualStudioCode();

        Optional<FoundIde> chosen = finder(OperatingSystem.WINDOWS, running(visualStudioCode, NINE))
                .choose(Optional.of(Ide.INTELLIJ));

        assertThat(chosen).hasValueSatisfying(found -> {
            assertThat(found.program()).as("the program chosen").isEqualTo(intellij);
            assertThat(found.running()).as("the chosen IDE is running").isFalse();
        });
    }

    @Test
    void aNamedIdeThatIsNotOnTheComputerGivesNone() throws IOException {
        Path visualStudioCode = installVisualStudioCode();

        Optional<FoundIde> chosen = finder(OperatingSystem.WINDOWS, running(visualStudioCode, NINE))
                .choose(Optional.of(Ide.INTELLIJ));

        assertThat(chosen).isEmpty();
    }

    @Test
    void withNothingRunningTheNewestInstalledIntellijComesFirst() throws IOException {
        installIntellij("IntelliJ IDEA 2025.2");
        Path newest = installIntellij("IntelliJ IDEA 2026.3.1");

        Optional<FoundIde> chosen = finder(OperatingSystem.WINDOWS, List.of()).choose(Optional.empty());

        assertThat(chosen).map(FoundIde::program).hasValue(newest.toRealPath());
    }

    @Test
    void aFolderThatOnlyLooksLikeAnInstallPlaceHoldsNoIde() throws IOException {
        install(programFiles.resolve("JetBrains/PyCharm 2026.1/bin/idea64.exe"));
        install(localAppData.resolve("Programs/Microsoft VS Code/bin/Code.exe"));

        List<FoundIde> found = finder(OperatingSystem.WINDOWS, List.of()).found();

        assertThat(found).isEmpty();
    }

    @Test
    void onWindowsAProgramNameMatchesInAnyCase() throws IOException {
        Path shouting = install(computer.resolve("elsewhere/CODE.EXE"));

        List<FoundIde> found = finder(OperatingSystem.WINDOWS, running(shouting, NINE)).found();

        assertThat(found).extracting(FoundIde::ide).containsExactly(Ide.VSCODE);
    }

    @Test
    void onMacOsAndLinuxNoUnclickedProgramIsUsed() throws IOException {
        for (OperatingSystem system : MAC_AND_LINUX) {
            List<Path> places = layOutEveryPlace(system);
            List<RunningProgram> processes = runningEach(places);

            List<FoundIde> found = new IdeFinder(IdeTable.ENTRIES, system, () -> processes, fixedRoots()).found();

            assertThat(places).as("fake install places laid out on %s", system).isNotEmpty();
            assertThat(found).as("IDEs found on %s with the switch off", system).isEmpty();
        }
    }

    @Test
    void aSwitchOffFinderStartsNothingForAnyUnprovedRow() throws IOException {
        Path clone = CourseTree.in(computer);
        CourseFolder courses = new CourseFolder(clone, LessonCatalog.read(clone, warning -> {
        }));
        for (OperatingSystem system : MAC_AND_LINUX) {
            List<Path> places = layOutEveryPlace(system);
            List<RunningProgram> processes = runningEach(places);
            RecordingLauncher launcher = new RecordingLauncher();
            IdeFinder finder = new IdeFinder(IdeTable.ENTRIES, system, () -> processes, fixedRoots());

            OpenAnswer answer = new IdeOpener(courses, finder, launcher, home(), line -> {
            }).open(new OpenRequest(CourseTree.COURSE, CourseTree.TEST_FILE, 3, Optional.empty()));

            assertThat(places).as("fake install places laid out on %s", system).isNotEmpty();
            assertThat(answer.reason()).as("the reason on %s with the switch off", system).hasValue("no-ide-found");
            assertThat(launcher.calls()).as("launches on %s with the switch off", system).isEmpty();
        }
    }

    @Test
    void withTheSwitchOnEveryMacOsAndLinuxPlaceIsFound() throws IOException {
        for (OperatingSystem system : MAC_AND_LINUX) {
            List<Path> places = layOutEveryPlace(system);

            List<FoundIde> found = withUnclickedPrograms(system, List.of()).found();

            assertThat(places).as("fake install places laid out on %s", system).isNotEmpty();
            assertThat(found).as("IDEs found on %s with the switch on, in the table's order", system)
                    .extracting(FoundIde::program).containsExactlyElementsOf(realPaths(places));
        }
    }

    @Test
    void withTheSwitchOnARunningIdeInItsPlaceComesBeforeTheInstalledOnes() throws IOException {
        layOutEveryPlace(OperatingSystem.LINUX);
        Path code = computer.resolve("usr/share/code/code").toRealPath();

        List<FoundIde> found = withUnclickedPrograms(OperatingSystem.LINUX, List.of(new RunningProgram(code, NINE)))
                .found();

        assertThat(found).as("the IDEs found on Linux").first().isEqualTo(new FoundIde(Ide.VSCODE, code, true));
    }

    @Test
    void withTheSwitchOnTheNewestIntellijFolderUnderOptComesFirst() throws IOException {
        install(computer.resolve("opt/idea-IU-252.1/bin/idea"));
        Path newest = install(computer.resolve("opt/idea-IU-263.2/bin/idea"));

        List<FoundIde> found = withUnclickedPrograms(OperatingSystem.LINUX, List.of()).found();

        assertThat(found).as("the IDEs found on Linux").extracting(FoundIde::program).first()
                .isEqualTo(newest.toRealPath());
    }

    @Test
    void runningElectronAndCodeOutsideThePlacesAreNeverChosen() throws IOException {
        List<RunningProgram> processes = runningEach(List.of(install(computer.resolve("elsewhere/Electron")),
                install(computer.resolve("elsewhere/Code")), install(computer.resolve("elsewhere/linux/code"))));

        for (OperatingSystem system : MAC_AND_LINUX) {
            List<FoundIde> found = withUnclickedPrograms(system, processes).found();

            assertThat(found).as("IDEs found on %s from programs running outside every install place", system)
                    .isEmpty();
        }
    }

    @Test
    void aScriptFoundInARowsPlaceNeverStarts() throws IOException {
        Path marker = computer.resolve("started.txt");
        Path script = install(computer.resolve("opt/idea-IU-263.2/bin/idea"));
        Files.writeString(script, "#!/bin/sh\ntouch '" + marker + "'\n");
        ProcessLauncher launcher = new ProcessLauncher(Map.of(), OperatingSystem.LINUX, Duration.ofSeconds(30));

        Optional<FoundIde> chosen = withUnclickedPrograms(OperatingSystem.LINUX, List.of()).choose(Optional.empty());
        LaunchOutcome outcome = launcher.launch(chosen.orElseThrow().program(), List.of(), computer);

        assertThat(outcome).as("a script that stands where IntelliJ IDEA's program would").isEqualTo(
                LaunchOutcome.LAUNCH_ERROR);
        assertThat(marker).as("the file the script would have written").doesNotExist();
    }

    @Test
    void aRootThatIsAnAbsoluteFolderIsThatFolder() {
        Map<String, String> environment = Map.of("HOME", "/home/learner");

        InstallRoots read = InstallRoots.read(List.of("/Applications", "/opt", "/usr/share", "HOME"), environment::get);

        assertThat(read.folder("/Applications")).as("the /Applications root").hasValue(Path.of("/Applications"));
        assertThat(read.folder("/opt")).as("the /opt root").hasValue(Path.of("/opt"));
        assertThat(read.folder("/usr/share")).as("the /usr/share root").hasValue(Path.of("/usr/share"));
        assertThat(read.folder("HOME")).as("the HOME root").hasValue(Path.of("/home/learner"));
    }

    @Test
    void withTheSwitchOffAnUnprovedRowIsSkipped() throws IOException {
        Path code = install(home().resolve("apps/code/code"));

        List<FoundIde> found = new IdeFinder(UNPROVED_ROWS, OperatingSystem.LINUX, () -> running(code, NINE),
                homeRoot()).found();

        assertThat(found).as("IDEs found from rows no click has proved, with the switch off").isEmpty();
    }

    @Test
    void withTheSwitchOnAnUnprovedRowIsUsed() throws IOException {
        Path code = install(home().resolve("apps/code/code"));

        List<FoundIde> found = IdeFinder.withUnclickedPrograms(UNPROVED_ROWS, OperatingSystem.LINUX,
                () -> running(code, NINE), homeRoot()).found();

        assertThat(found).containsExactly(new FoundIde(Ide.VSCODE, code.toRealPath(), true));
    }

    @Test
    void onMacOsAndLinuxARunningProgramOutsideItsInstallPlacesIsNotUsed() throws IOException {
        Path elsewhere = install(computer.resolve("elsewhere/code"));

        for (OperatingSystem system : List.of(OperatingSystem.MAC, OperatingSystem.LINUX)) {
            List<FoundIde> found = IdeFinder.withUnclickedPrograms(UNPROVED_ROWS, system,
                    () -> running(elsewhere, NINE), homeRoot()).found();

            assertThat(found).as("IDEs found on %s from a program running outside its row's install places", system)
                    .isEmpty();
        }
    }

    @Test
    void aProcessOfAnotherProgramIsNotAnIde() throws IOException {
        Path notepad = install(computer.resolve("Windows/notepad.exe"));

        List<FoundIde> found = finder(OperatingSystem.WINDOWS, running(notepad, NINE)).found();

        assertThat(found).isEmpty();
    }

    @Test
    void aRunningProgramThatIsGoneFromTheDiskIsSkipped() {
        Path gone = computer.resolve("gone/idea64.exe");

        List<FoundIde> found = finder(OperatingSystem.WINDOWS, running(gone, NINE)).found();

        assertThat(found).isEmpty();
    }

    @Test
    void aProcessWithNoProgramFileNameIsSkipped() {
        Path root = computer.getRoot();

        List<FoundIde> found = finder(OperatingSystem.WINDOWS, running(root, NINE)).found();

        assertThat(found).isEmpty();
    }

    @Test
    void aRootThisComputerLacksIsSkipped() throws IOException {
        installVisualStudioCode();
        roots = new InstallRoots(Map.of("ProgramFiles", programFiles));

        List<FoundIde> found = finder(OperatingSystem.WINDOWS, List.of()).found();

        assertThat(found).isEmpty();
    }

    @Test
    void aRunningInstalledIdeIsListedOnceAsRunning() throws IOException {
        Path intellij = installIntellij("IntelliJ IDEA 2026.3.1");

        List<FoundIde> found = finder(OperatingSystem.WINDOWS, running(intellij, NINE)).found();

        assertThat(found).containsExactly(new FoundIde(Ide.INTELLIJ, intellij.toRealPath(), true));
    }

    @Test
    void theFoundListPutsEveryRunningIdeBeforeEveryInstalledOne() throws IOException {
        Path intellij = installIntellij("IntelliJ IDEA 2026.3.1");
        Path visualStudioCode = installVisualStudioCode();

        List<FoundIde> found = finder(OperatingSystem.WINDOWS, running(visualStudioCode, NINE)).found();

        assertThat(found).containsExactly(new FoundIde(Ide.VSCODE, visualStudioCode.toRealPath(), true),
                new FoundIde(Ide.INTELLIJ, intellij.toRealPath(), false));
    }

    @Test
    void theShortIdIsEightHexadecimalDigits() {
        FoundIde intellij = new FoundIde(Ide.INTELLIJ, Path.of("one", "idea64.exe"), false);

        assertThat(intellij.id()).as("the short ID").matches("[0-9a-f]{8}");
    }

    @Test
    void twoProgramsOfOneIdeHaveDifferentShortIds() {
        FoundIde intellij = new FoundIde(Ide.INTELLIJ, Path.of("one", "idea64.exe"), false);
        FoundIde other = new FoundIde(Ide.INTELLIJ, Path.of("two", "idea64.exe"), false);

        assertThat(intellij.id()).as("the short ID of a second program").isNotEqualTo(other.id());
    }

    @Test
    void theShortIdIsTheStartOfTheSha256OfTheProgramPath() {
        // SHA-256 of the three letters "abc", the standard's own first example, starts with ba7816bf.
        FoundIde found = new FoundIde(Ide.VSCODE, Path.of("abc"), false);

        assertThat(found.id()).isEqualTo("ba7816bf");
    }

    @Test
    void theRootsAreTheEnvironmentValuesThatArePaths() {
        Map<String, String> environment = Map.of("ProgramFiles", "C:/Program Files", "LOCALAPPDATA", " ",
                "HOMEDRIVE", "bad\u0000path");

        InstallRoots read = InstallRoots.read(List.of("ProgramFiles", "LOCALAPPDATA", "HOMEDRIVE", "APPDATA"),
                environment::get);

        assertThat(read.folders()).as("the roots kept: a blank value and one that is no path are left out")
                .containsOnlyKeys("ProgramFiles");
        assertThat(read.folder("ProgramFiles")).as("the ProgramFiles root").hasValue(Path.of("C:/Program Files"));
        assertThat(read.folder("APPDATA")).as("a root the environment does not set").isEmpty();
    }

    private IdeFinder finder(OperatingSystem system, List<RunningProgram> processes) {
        return new IdeFinder(IdeTable.ENTRIES, system, () -> processes, roots);
    }

    private static ProgramEntry unprovedRow(OperatingSystem system) {
        return new ProgramEntry(Ide.VSCODE, system, "code", List.of(new InstallPlace("HOME", "apps/code/code")),
                "a test row", Optional.empty());
    }

    private Path home() {
        return computer.resolve("home");
    }

    private InstallRoots fixedRoots() {
        return new InstallRoots(Map.of("/Applications", computer.resolve("Applications"), "/opt",
                computer.resolve("opt"), "/usr/share", computer.resolve("usr/share"), "HOME", home()));
    }

    private IdeFinder withUnclickedPrograms(OperatingSystem system, List<RunningProgram> processes) {
        return IdeFinder.withUnclickedPrograms(IdeTable.ENTRIES, system, () -> processes, fixedRoots());
    }

    private List<Path> layOutEveryPlace(OperatingSystem system) throws IOException {
        // One fake program in every install place of the system's rows, a version where a folder name ends in "*".
        List<Path> programs = new ArrayList<>();
        for (ProgramEntry entry : IdeTable.ENTRIES.stream().filter(row -> row.system() == system).toList()) {
            for (InstallPlace place : entry.places()) {
                Path root = fixedRoots().folder(place.root()).orElseThrow();
                programs.add(install(root.resolve(place.below().replace("*", " 2026.3"))));
            }
        }
        return programs;
    }

    private static List<Path> realPaths(List<Path> programs) throws IOException {
        List<Path> real = new ArrayList<>();
        for (Path program : programs) {
            real.add(program.toRealPath());
        }
        return real;
    }

    private InstallRoots homeRoot() {
        return new InstallRoots(Map.of("HOME", home()));
    }

    private static List<RunningProgram> running(Path program, Instant started) {
        return List.of(new RunningProgram(program, started));
    }

    private static List<RunningProgram> runningEach(List<Path> programs) {
        return programs.stream().map(program -> new RunningProgram(program, NINE)).toList();
    }

    private Path installIntellij(String folder) throws IOException {
        return install(programFiles.resolve("JetBrains").resolve(folder).resolve("bin/idea64.exe"));
    }

    private Path installVisualStudioCode() throws IOException {
        return install(localAppData.resolve("Programs/Microsoft VS Code/Code.exe"));
    }

    private static Path install(Path program) throws IOException {
        Files.createDirectories(program.getParent());
        return Files.writeString(program, "not a real program");
    }
}

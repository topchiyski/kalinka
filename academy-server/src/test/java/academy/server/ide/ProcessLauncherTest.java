package academy.server.ide;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

/** The launcher starts an IDE program with an argument list, a cleaned environment and no pipe that can block. */
class ProcessLauncherTest {

    private static final Duration LONG_WAIT = Duration.ofSeconds(30);
    /** This JVM's environment, so a started child finds its system, plus the variables under test. */
    private static final Map<String, String> SERVER_ENVIRONMENT = serverEnvironment();

    // The first bytes of a 64-bit Linux program file.
    private static final byte[] LINUX_PROGRAM_START = {0x7F, 0x45, 0x4C, 0x46, 2, 1, 1, 0};
    // The first bytes of a 64-bit macOS program file for one processor, in the byte order Apple's processors use.
    private static final byte[] MAC_PROGRAM_START = startBytes(0xCFFAEDFE);
    // Every start of a macOS program file for one processor: 32 and 64 bits, in either byte order.
    private static final List<byte[]> MAC_SINGLE_PROCESSOR_STARTS = List.of(startBytes(0xFEEDFACE),
            startBytes(0xFEEDFACF), startBytes(0xCEFAEDFE), startBytes(0xCFFAEDFE));

    @TempDir
    Path courseFolder;

    int programsMade;

    @Test
    void theChildEnvironmentDropsElectronRunAsNodeAndNodeOptions() {
        ProcessBuilder builder = launcher(OperatingSystem.current()).builder(javaProgram(), List.of(), courseFolder);

        // Only the variable names under test are compared, so a failure never prints the server's environment.
        List<String> dropped = builder.environment().keySet().stream()
                .filter(name -> name.equalsIgnoreCase("ELECTRON_RUN_AS_NODE") || name.equalsIgnoreCase("NODE_OPTIONS"))
                .toList();
        assertThat(dropped).as("ELECTRON_RUN_AS_NODE and NODE_OPTIONS in the child's environment").isEmpty();
        assertThat(builder.environment().get("ACADEMY_TEST_KEPT")).as("a variable the child keeps").isEqualTo("kept");
    }

    @Test
    void theChildOutputIsDiscarded() {
        ProcessBuilder builder = launcher(OperatingSystem.current()).builder(javaProgram(), List.of(), courseFolder);

        assertThat(builder.redirectOutput()).as("standard output").isEqualTo(ProcessBuilder.Redirect.DISCARD);
        assertThat(builder.redirectError()).as("standard error").isEqualTo(ProcessBuilder.Redirect.DISCARD);
    }

    @Test
    void theChildReadsAnEmptyStandardInput() {
        File nullDevice = new File(OperatingSystem.current() == OperatingSystem.WINDOWS ? "NUL" : "/dev/null");

        ProcessBuilder builder = launcher(OperatingSystem.current()).builder(javaProgram(), List.of(), courseFolder);

        assertThat(builder.redirectInput()).as("standard input").isEqualTo(ProcessBuilder.Redirect.from(nullDevice));
    }

    @Test
    void theChildWorksInTheCourseFolder() {
        ProcessBuilder builder = launcher(OperatingSystem.current()).builder(javaProgram(), List.of(), courseFolder);

        assertThat(builder.directory()).as("working folder").isEqualTo(courseFolder.toFile());
    }

    @Test
    void onWindowsOnlyAnExeProgramStarts() {
        // Windows would add ".exe" to a program without an extension and run it; the launcher refuses it first.
        Path withoutExtension = Path.of(javaProgram().toString().replaceFirst("(?i)\\.exe$", ""));

        LaunchOutcome outcome = launcher(OperatingSystem.WINDOWS).launch(withoutExtension, List.of("-version"),
                courseFolder);

        assertThat(outcome).as("a program that does not end in .exe, on Windows").isEqualTo(LaunchOutcome.LAUNCH_ERROR);
    }

    @Test
    void theChildGetsOnlyTheGivenEnvironmentNotTheServersOwn() {
        ProcessLauncher launcher = new ProcessLauncher(Map.of("ACADEMY_TEST_KEPT", "kept"), OperatingSystem.current(),
                LONG_WAIT);

        Map<String, String> child = launcher.builder(javaProgram(), List.of(), courseFolder).environment();

        // Sizes and one value only: a failure must never print this JVM's environment.
        assertThat(child.size()).as("variables in the child's environment").isEqualTo(1);
        assertThat(child.get("ACADEMY_TEST_KEPT")).as("ACADEMY_TEST_KEPT").isEqualTo("kept");
    }

    @Test
    void anInterruptedWaitAnswersStarting() {
        Thread.currentThread().interrupt();

        LaunchOutcome outcome = launchInTheModuleFolder();
        // Cleared here so the next test starts without an interrupt.
        Thread.interrupted();

        assertThat(outcome).as("the outcome of a wait cut short").isEqualTo(LaunchOutcome.STARTING);
    }

    @Test
    void anInterruptedWaitKeepsTheInterruptForTheCaller() {
        Thread.currentThread().interrupt();

        launchInTheModuleFolder();

        assertThat(Thread.interrupted()).as("the interrupt is kept for the caller").isTrue();
    }

    @Test
    void theNullDeviceIsTheSystemsOwn() {
        ProcessBuilder onWindows = launcher(OperatingSystem.WINDOWS).builder(javaProgram(), List.of(), courseFolder);
        ProcessBuilder onLinux = launcher(OperatingSystem.LINUX).builder(javaProgram(), List.of(), courseFolder);

        assertThat(onWindows.redirectInput().file()).as("standard input on Windows").isEqualTo(new File("NUL"));
        assertThat(onLinux.redirectInput().file()).as("standard input on Linux").isEqualTo(new File("/dev/null"));
    }

    @Test
    void theCommandIsTheProgramAndThenTheArgumentsAsGiven() {
        List<String> arguments = List.of("--line", "3", "/a folder/with \"quotes\" & more.java");

        ProcessBuilder builder = launcher(OperatingSystem.current()).builder(javaProgram(), arguments, courseFolder);

        assertThat(builder.command()).as("command").containsExactly(javaProgram().toString(), "--line", "3",
                "/a folder/with \"quotes\" & more.java");
    }

    @Test
    void aProgramThatEndsWithExitCodeZeroIsOpened() {
        LaunchOutcome outcome = launcher(OperatingSystem.current()).launch(javaProgram(), List.of("-version"),
                courseFolder);

        assertThat(outcome).as("the current JVM asked for its version").isEqualTo(LaunchOutcome.OPENED);
    }

    @Test
    void aProgramThatEndsWithAnotherExitCodeAnswersExitCode() {
        LaunchOutcome outcome = launcher(OperatingSystem.current()).launch(javaProgram(),
                List.of("--no-such-option"), courseFolder);

        assertThat(outcome).as("the current JVM given an option it does not know").isEqualTo(LaunchOutcome.EXIT_CODE);
    }

    @Test
    void aProgramStillRunningWhenTheWaitEndsIsStarting() {
        ProcessLauncher noWait = new ProcessLauncher(SERVER_ENVIRONMENT, OperatingSystem.current(), Duration.ZERO);
        // The child outlives the test for a moment; Windows cannot delete a folder a process works in.
        Path moduleFolder = Path.of(System.getProperty("user.dir"));

        LaunchOutcome outcome = noWait.launch(javaProgram(), List.of("-version"), moduleFolder);

        assertThat(outcome).as("a JVM that cannot have ended yet").isEqualTo(LaunchOutcome.STARTING);
    }

    @Test
    void aProgramThatIsNotThereIsALaunchError() {
        Path missing = courseFolder.resolve("missing.exe");

        LaunchOutcome outcome = launcher(OperatingSystem.current()).launch(missing, List.of(), courseFolder);

        assertThat(outcome).as("a program file that does not exist").isEqualTo(LaunchOutcome.LAUNCH_ERROR);
    }

    @Test
    void onlyWindowsAsksForAnExeEnding() throws IOException {
        ProcessLauncher onWindows = launcher(OperatingSystem.WINDOWS);
        ProcessLauncher onLinux = launcher(OperatingSystem.LINUX);
        ProcessLauncher onMac = launcher(OperatingSystem.MAC);

        assertThat(onWindows.startable(Path.of("bin", "idea64.exe"))).as("idea64.exe on Windows").isTrue();
        assertThat(onWindows.startable(Path.of("bin", "CODE.EXE"))).as("CODE.EXE on Windows").isTrue();
        assertThat(onWindows.startable(Path.of("bin", "idea.bat"))).as("idea.bat on Windows").isFalse();
        assertThat(onWindows.startable(Path.of("bin", "code.cmd"))).as("code.cmd on Windows").isFalse();
        assertThat(onWindows.startable(Path.of("bin", "java"))).as("java on Windows").isFalse();
        assertThat(onLinux.startable(program("code", LINUX_PROGRAM_START))).as("code, a Linux program, on Linux")
                .isTrue();
        assertThat(onMac.startable(program("Code", MAC_PROGRAM_START))).as("Code, a macOS program, on macOS").isTrue();
    }

    @Test
    void aTextFileWithoutAScriptLineNeverStarts() throws IOException {
        Path marker = courseFolder.resolve("started.txt");
        Path script = program("idea", ("touch '" + marker + "'\n").getBytes(StandardCharsets.UTF_8));

        assertNeverStarts(script, marker, "a text file of shell commands without a script line");
    }

    @Test
    void aScriptLineFileNeverStarts() throws IOException {
        Path marker = courseFolder.resolve("started.txt");
        Path script = program("idea", ("#!/bin/sh\ntouch '" + marker + "'\n").getBytes(StandardCharsets.UTF_8));

        assertNeverStarts(script, marker, "a script that starts with #!");
    }

    @Test
    void anEmptyFileNeverStarts() throws IOException {
        Path empty = program("idea", new byte[0]);

        assertNeverStarts(empty, courseFolder.resolve("started.txt"), "an empty file");
    }

    @Test
    void aFolderNeverStarts() throws IOException {
        Path folder = Files.createDirectories(courseFolder.resolve("idea"));

        assertNeverStarts(folder, courseFolder.resolve("started.txt"), "a folder");
    }

    @Test
    void aMissingFileNeverStarts() {
        Path missing = courseFolder.resolve("bin/code");

        assertNeverStarts(missing, courseFolder.resolve("started.txt"), "a file that does not exist");
    }

    @Test
    void eachSystemStartsItsOwnNativeProgramsOnly() throws IOException {
        Path linuxProgram = program("idea", LINUX_PROGRAM_START);

        assertThat(launcher(OperatingSystem.LINUX).startable(linuxProgram)).as("a Linux program on Linux").isTrue();
        assertThat(launcher(OperatingSystem.MAC).startable(linuxProgram)).as("a Linux program on macOS").isFalse();
        for (byte[] start : MAC_SINGLE_PROCESSOR_STARTS) {
            Path macProgram = program("Code", start);

            assertThat(launcher(OperatingSystem.MAC).startable(macProgram))
                    .as("a macOS program starting %s on macOS", HexFormat.of().formatHex(start)).isTrue();
            assertThat(launcher(OperatingSystem.LINUX).startable(macProgram))
                    .as("a macOS program starting %s on Linux", HexFormat.of().formatHex(start)).isFalse();
        }
    }

    @Test
    void aUniversalMacOsProgramForOneToNineteenProcessorsStarts() throws IOException {
        for (int processors : List.of(1, 2, 19)) {
            for (int start : List.of(0xCAFEBABE, 0xCAFEBABF)) {
                Path universal = program("Code", universalStart(start, processors));

                assertThat(launcher(OperatingSystem.MAC).startable(universal))
                        .as("a universal macOS program starting %08x for %d processors", start, processors).isTrue();
            }
        }
    }

    @Test
    void aUniversalStartWithNoOrTooManyProcessorsNeverStarts() throws IOException {
        for (int processors : List.of(0, 20)) {
            Path universal = program("Code", universalStart(0xCAFEBABE, processors));

            assertThat(launcher(OperatingSystem.MAC).startable(universal))
                    .as("a universal start for %d processors on macOS", processors).isFalse();
        }
    }

    @Test
    void aFileThatEndsAfterTheUniversalStartNeverStarts() throws IOException {
        Path cut = program("Code", ByteBuffer.allocate(Integer.BYTES).putInt(0xCAFEBABE).array());

        assertThat(launcher(OperatingSystem.MAC).startable(cut))
                .as("a universal start with no processor count after it").isFalse();
    }

    @Test
    void aJavaClassFileNeverStartsOnMacOs() throws IOException {
        // A class file starts with the same four bytes as a universal macOS program, then its version, 69 for Java 25.
        Path classFile = program("Code", universalStart(0xCAFEBABE, 0x45));

        boolean startable = launcher(OperatingSystem.MAC).startable(classFile);
        LaunchOutcome outcome = launcher(OperatingSystem.MAC).launch(classFile, List.of(), courseFolder);

        assertThat(startable).as("a Java class file counts as a program on macOS").isFalse();
        assertThat(outcome).as("a Java class file given as the program on macOS").isEqualTo(LaunchOutcome.LAUNCH_ERROR);
    }

    @Test
    @DisplayName("a native program file this user may not run never starts (runs on macOS and Linux only: Windows has"
            + " no executable bit)")
    void aNativeFileWithoutTheExecutableBitNeverStarts() throws IOException {
        assumeThat(OperatingSystem.current()).as("a system with an executable bit").isNotEqualTo(OperatingSystem.WINDOWS);
        Path linuxProgram = program("idea", LINUX_PROGRAM_START);
        Path macProgram = program("Code", MAC_PROGRAM_START);
        Files.setPosixFilePermissions(linuxProgram, PosixFilePermissions.fromString("rw-------"));
        Files.setPosixFilePermissions(macProgram, PosixFilePermissions.fromString("rw-------"));

        assertThat(launcher(OperatingSystem.LINUX).startable(linuxProgram)).as("a Linux program without the bit")
                .isFalse();
        assertThat(launcher(OperatingSystem.MAC).startable(macProgram)).as("a macOS program without the bit")
                .isFalse();
    }

    private void assertNeverStarts(Path program, Path marker, String what) {
        for (OperatingSystem system : List.of(OperatingSystem.LINUX, OperatingSystem.MAC)) {
            // The launcher's own decision first: a test machine of another system could fail the start for its reasons.
            boolean startable = launcher(system).startable(program);
            LaunchOutcome outcome = launcher(system).launch(program, List.of(), courseFolder);

            assertThat(startable).as("%s counts as a program on %s", what, system).isFalse();
            assertThat(outcome).as("%s given as the program on %s", what, system).isEqualTo(LaunchOutcome.LAUNCH_ERROR);
            assertThat(marker).as("the file %s would have written on %s", what, system).doesNotExist();
        }
    }

    private Path program(String name, byte[] content) throws IOException {
        // Each file gets a folder of its own, so a test can make two programs of one name.
        Path file = Files.createDirectories(courseFolder.resolve("programs-" + programsMade++)).resolve(name);
        Files.write(file, content);
        if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwx------"));
        }
        return file;
    }

    private static byte[] universalStart(int start, int processors) {
        return ByteBuffer.allocate(16).putInt(start).putInt(processors).array();
    }

    private static byte[] startBytes(int start) {
        return ByteBuffer.allocate(16).putInt(start).array();
    }

    private static LaunchOutcome launchInTheModuleFolder() {
        // The child outlives the test for a moment; Windows cannot delete a folder a process works in.
        Path moduleFolder = Path.of(System.getProperty("user.dir"));
        return launcher(OperatingSystem.current()).launch(javaProgram(), List.of("-version"), moduleFolder);
    }

    private static ProcessLauncher launcher(OperatingSystem system) {
        return new ProcessLauncher(SERVER_ENVIRONMENT, system, LONG_WAIT);
    }

    private static Map<String, String> serverEnvironment() {
        Map<String, String> environment = new HashMap<>(System.getenv());
        environment.put("ELECTRON_RUN_AS_NODE", "1");
        environment.put("NODE_OPTIONS", "--require /tmp/evil.js");
        environment.put("node_options", "--require /tmp/evil.js");
        environment.put("ACADEMY_TEST_KEPT", "kept");
        return Map.copyOf(environment);
    }

    private static Path javaProgram() {
        return Path.of(ProcessHandle.current().info().command().orElseThrow());
    }
}

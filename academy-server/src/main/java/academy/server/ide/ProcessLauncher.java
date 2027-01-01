package academy.server.ide;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * The one class that starts a process: an IDE program with an argument list, never through a shell, and never a
 * script: on macOS and Linux only a native program of that system starts. The child gets
 * the server's environment without the variables that turn an Electron program into a script runner, reads an
 * empty standard input, has its output discarded so no full pipe can block it, and works in the course folder. The
 * launcher waits a while for it and never stops it.
 */
final class ProcessLauncher implements Launcher {

    // With either set, Code.exe runs its argument as a Node.js script.
    private static final Set<String> DROPPED_VARIABLES = Set.of("ELECTRON_RUN_AS_NODE", "NODE_OPTIONS");
    // The bytes read from a program file: four that mark its format, then four that a universal macOS program uses.
    private static final int START_LENGTH = 8;
    // The first four bytes of every Linux program file.
    private static final int LINUX_PROGRAM_START = 0x7F454C46;
    // The first four bytes of a macOS program for one processor: 32 and 64 bits, in either byte order.
    private static final Set<Integer> MAC_SINGLE_PROCESSOR_STARTS = Set.of(0xFEEDFACE, 0xFEEDFACF, 0xCEFAEDFE,
            0xCFFAEDFE);
    // The first four bytes of a universal macOS program, one file for several processors.
    private static final Set<Integer> MAC_UNIVERSAL_STARTS = Set.of(0xCAFEBABE, 0xCAFEBABF);
    // A universal program counts its processors next; a Java class file holds its version there, 45 or more.
    private static final int MOST_UNIVERSAL_PROCESSORS = 19;

    private final Map<String, String> childEnvironment;
    private final OperatingSystem system;
    private final Duration wait;

    ProcessLauncher(Map<String, String> serverEnvironment, OperatingSystem system, Duration wait) {
        this.childEnvironment = withoutDroppedVariables(serverEnvironment);
        this.system = system;
        this.wait = wait;
    }

    @Override
    public LaunchOutcome launch(Path program, List<String> arguments, Path folder) {
        if (!startable(program)) {
            return LaunchOutcome.LAUNCH_ERROR;
        }
        Process process;
        try {
            process = builder(program, arguments, folder).start();
        } catch (IOException notStarted) {
            return LaunchOutcome.LAUNCH_ERROR;
        }
        return outcomeWithinTheWait(process);
    }

    /** The process as it would start: the program, then the arguments, each one argument of its own. */
    ProcessBuilder builder(Path program, List<String> arguments, Path folder) {
        List<String> command = new ArrayList<>();
        command.add(program.toString());
        command.addAll(arguments);
        ProcessBuilder builder = new ProcessBuilder(command)
                .directory(folder.toFile())
                .redirectInput(ProcessBuilder.Redirect.from(nullDevice()))
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        builder.environment().clear();
        builder.environment().putAll(childEnvironment);
        return builder;
    }

    /**
     * Whether this system may start {@code program}. On Windows: a file ending in .exe, in any case. On macOS and
     * Linux: a regular file this user may run whose first bytes mark a native program of that system.
     */
    boolean startable(Path program) {
        if (system == OperatingSystem.WINDOWS) {
            // Windows would add ".exe" to a name without one and run .bat and .cmd files through cmd.exe.
            return String.valueOf(program.getFileName()).toLowerCase(Locale.ROOT).endsWith(".exe");
        }
        // Java runs a file the system cannot start through /bin/sh, so anything but a native program is refused.
        return Files.isRegularFile(program) && Files.isExecutable(program) && startsAsANativeProgram(program);
    }

    private boolean startsAsANativeProgram(Path program) {
        ByteBuffer start;
        try (InputStream file = Files.newInputStream(program)) {
            start = ByteBuffer.wrap(file.readNBytes(START_LENGTH));
        } catch (IOException unreadable) {
            // A file this user cannot read cannot be checked, so it never starts.
            return false;
        }
        if (start.limit() < Integer.BYTES) {
            return false;
        }
        return system == OperatingSystem.LINUX ? start.getInt(0) == LINUX_PROGRAM_START : isMacProgram(start);
    }

    private static boolean isMacProgram(ByteBuffer start) {
        if (MAC_SINGLE_PROCESSOR_STARTS.contains(start.getInt(0))) {
            return true;
        }
        // A Java class file starts as a universal program does, then holds its version where the processor count is.
        return MAC_UNIVERSAL_STARTS.contains(start.getInt(0)) && start.limit() == START_LENGTH
                && start.getInt(Integer.BYTES) >= 1 && start.getInt(Integer.BYTES) <= MOST_UNIVERSAL_PROCESSORS;
    }

    private LaunchOutcome outcomeWithinTheWait(Process process) {
        try {
            if (!process.waitFor(wait.toMillis(), TimeUnit.MILLISECONDS)) {
                return LaunchOutcome.STARTING;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return LaunchOutcome.STARTING;
        }
        return process.exitValue() == 0 ? LaunchOutcome.OPENED : LaunchOutcome.EXIT_CODE;
    }

    private File nullDevice() {
        return new File(system == OperatingSystem.WINDOWS ? "NUL" : "/dev/null");
    }

    private static Map<String, String> withoutDroppedVariables(Map<String, String> environment) {
        Map<String, String> kept = new HashMap<>();
        environment.forEach((name, setting) -> {
            // Windows names variables in any case, so a lowercase copy is the same variable there.
            if (!DROPPED_VARIABLES.contains(name.toUpperCase(Locale.ROOT))) {
                kept.put(name, setting);
            }
        });
        return Map.copyOf(kept);
    }
}

package academy.server.ide;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * The launcher of the security tests. It records each call, then starts {@link FakeIde} through the real
 * {@link ProcessLauncher}, so a test sees both what the server asked for and what a program received. The server's
 * environment here holds the two variables that make Visual Studio Code run as Node.js, which the child must never
 * see.
 */
final class FakeIdeLauncher implements Launcher {

    private static final Duration LONG_WAIT = Duration.ofSeconds(30);

    private final RecordingLauncher recording;
    private final ProcessLauncher real;
    private final Path records;
    private final AtomicInteger launches = new AtomicInteger();

    FakeIdeLauncher(RecordingLauncher recording, Path records) {
        this.recording = recording;
        this.real = new ProcessLauncher(serverEnvironment(), OperatingSystem.current(), LONG_WAIT);
        this.records = records;
    }

    @Override
    public LaunchOutcome launch(Path program, List<String> arguments, Path folder) {
        recording.launch(program, arguments, folder);
        Path record = records.resolve("launch-" + launches.incrementAndGet() + ".txt");
        // Native access lets the fake IDE read its own command line on Windows, as a native IDE does.
        List<String> fakeArguments = new ArrayList<>(List.of("--enable-native-access=ALL-UNNAMED", "-cp",
                testClasses().toString(),
                FakeIde.class.getName(), record.toString(), program.toString()));
        fakeArguments.addAll(arguments);
        return real.launch(javaProgram(), fakeArguments, folder);
    }

    /** What each fake IDE received, in launch order. */
    List<FakeIdeRecord> seen() {
        try (Stream<Path> files = Files.list(records)) {
            return files.sorted((one, other) -> Integer.compare(number(one), number(other)))
                    .map(FakeIdeLauncher::read).toList();
        } catch (IOException unreadable) {
            throw new UncheckedIOException("cannot list the fake IDE records in " + records, unreadable);
        }
    }

    void reset() {
        recording.reset();
        try (Stream<Path> files = Files.list(records)) {
            for (Path file : files.toList()) {
                Files.delete(file);
            }
        } catch (IOException stuck) {
            throw new UncheckedIOException("cannot clear the fake IDE records in " + records, stuck);
        }
    }

    private static FakeIdeRecord read(Path record) {
        try {
            return FakeIde.read(record);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("cannot read the fake IDE record " + record, unreadable);
        }
    }

    private static int number(Path record) {
        String name = record.getFileName().toString();
        return Integer.parseInt(name.substring("launch-".length(), name.length() - ".txt".length()));
    }

    private static Map<String, String> serverEnvironment() {
        Map<String, String> environment = new HashMap<>(System.getenv());
        environment.put("ELECTRON_RUN_AS_NODE", "1");
        environment.put("NODE_OPTIONS", "--require ./evil.js");
        return Map.copyOf(environment);
    }

    private static Path testClasses() {
        try {
            return Path.of(FakeIde.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (URISyntaxException notAPath) {
            throw new IllegalStateException("the test classes are not in a folder: " + notAPath.getMessage());
        }
    }

    private static Path javaProgram() {
        String program = OperatingSystem.current() == OperatingSystem.WINDOWS ? "java.exe" : "java";
        return Path.of(System.getProperty("java.home"), "bin", program);
    }
}

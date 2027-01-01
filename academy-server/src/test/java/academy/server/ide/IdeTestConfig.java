package academy.server.ide;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * The server's IDE beans on the test computer of {@link CourseTree}: a launcher that records each call and starts
 * the fake IDE, and a finder that sees IntelliJ IDEA running and Visual Studio Code installed. The clone comes from
 * {@code academy.repository}.
 */
@TestConfiguration(proxyBeanMethods = false)
class IdeTestConfig {

    static final Instant INTELLIJ_STARTED = Instant.parse("2026-12-13T09:00:00Z");

    @Bean
    RecordingLauncher recordingLauncher() {
        return new RecordingLauncher();
    }

    @Bean
    @Primary
    FakeIdeLauncher fakeIdeLauncher(RecordingLauncher recording, Environment environment) throws IOException {
        Path records = Files.createDirectories(computer(environment).resolve("fake-ide-records"));
        return new FakeIdeLauncher(recording, records);
    }

    @Bean
    @Primary
    IdeFinder testComputerFinder(Environment environment) {
        Path computer = computer(environment);
        RunningProgram intellij = new RunningProgram(computer.resolve(CourseTree.INTELLIJ_PROGRAM), INTELLIJ_STARTED);
        InstallRoots roots = new InstallRoots(Map.of("LOCALAPPDATA", computer.resolve("local")));
        return new IdeFinder(IdeTable.ENTRIES, OperatingSystem.WINDOWS, () -> List.of(intellij), roots);
    }

    private static Path computer(Environment environment) {
        return Path.of(environment.getRequiredProperty("academy.repository")).getParent();
    }
}

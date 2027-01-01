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
 * What a page test imports to press Open in IDE without an IDE: the server's own opener, with a launcher that starts
 * nothing and a finder that sees IntelliJ IDEA running. The IDE's program is a text file in the test's academy home.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PageOpenerSeam {

    private static final Instant INTELLIJ_STARTED = Instant.parse("2026-12-28T09:00:00Z");

    @Bean
    @Primary
    SeenLaunches seenLaunches() {
        return new SeenLaunches();
    }

    @Bean
    @Primary
    IdeFinder pageTestFinder(Environment environment) throws IOException {
        Path program = Path.of(environment.getRequiredProperty("academy.home")).resolve(CourseTree.INTELLIJ_PROGRAM);
        Files.createDirectories(program.getParent());
        Files.writeString(program, "not a real program");
        RunningProgram intellij = new RunningProgram(program, INTELLIJ_STARTED);
        return new IdeFinder(IdeTable.ENTRIES, OperatingSystem.WINDOWS, () -> List.of(intellij),
                new InstallRoots(Map.of()));
    }
}

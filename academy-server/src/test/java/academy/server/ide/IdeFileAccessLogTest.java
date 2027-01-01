package academy.server.ide;

import academy.server.LogLines;
import academy.server.catalog.LessonCatalog;
import academy.testkit.TestCase;
import ch.qos.logback.classic.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Open in IDE reads a course file outside the event log: the server's opener writes one information line for it. */
class IdeFileAccessLogTest {

    @TempDir
    Path computer;

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-07")
    void eachOpenInIdeRequestIsOneInfoLineUnderTheIdeLogger() {
        Path clone = CourseTree.in(computer);
        CourseFolder courses = new CourseFolder(clone, LessonCatalog.read(clone, warning -> {
        }));
        IdeFinder nothingInstalled = new IdeFinder(IdeTable.ENTRIES, OperatingSystem.WINDOWS, List::of,
                new InstallRoots(Map.of()));
        IdeOpener opener = new IdeConfig().ideOpener(courses, nothingInstalled, new RecordingLauncher());

        try (LogLines log = LogLines.of(IdeConfig.class)) {
            opener.open(new OpenRequest(CourseTree.COURSE, CourseTree.TEST_FILE, 3, Optional.empty()));

            assertThat(log.at(Level.INFO)).singleElement().asString()
                    .startsWith("open in IDE: ").endsWith("file " + CourseTree.TEST_FILE);
        }
    }
}

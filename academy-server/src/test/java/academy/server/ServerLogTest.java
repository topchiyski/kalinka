package academy.server;

import academy.core.event.Event;
import academy.core.event.TestFinished;
import academy.core.home.AcademyHome;
import academy.server.catalog.LessonCatalog;
import academy.server.ingest.Ingestor;
import academy.server.progress.ProgressController;
import academy.testkit.TestCase;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.rolling.FixedWindowRollingPolicy;
import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.SizeBasedTriggeringPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The running server's logging: the lines its boundaries write, and the one rolling file kalinka.log, masked, that
 * gets them. The file is read from the log folder the build sets for tests, never the real home.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServerLogTest {

    private static final Logger LOG = LoggerFactory.getLogger(ServerLogTest.class);
    private static final String ITEM = "rest-assured/01-first-request/exercise-1";
    private static final Duration WAIT = Duration.ofSeconds(10);

    @TempDir
    static Path home;

    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    @Autowired
    Ingestor ingestor;

    @Autowired
    AcademyServerProperties properties;

    @Autowired
    JsonMapper json;

    @Autowired
    LessonCatalog catalog;

    @Autowired
    Clock clock;

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-04")
    void eachIngestBatchIsOneDebugLineWithItsOffsetsAndLineCount() {
        try (LogLines log = LogLines.of(Ingestor.class)) {
            new Learner(home).append(Learner.finished(ITEM, "PASSED", Learner.caught("bug-answers-200")));
            ingestor.requestRun();

            Await.until(WAIT, () -> !batchLines(log).isEmpty(), "an ingest batch line");
            assertThat(batchLines(log)).first().asString()
                    .matches("ingest batch: 1 lines read from offset \\d+ to \\d+");
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-04")
    void aSkippedLineIsAWarningWithItsNumberAndTheReasonAndNoHomePath() throws IOException {
        try (LogLines log = LogLines.of(Ingestor.class)) {
            new Learner(home).append(Learner.finished(ITEM, "PASSED"));
            Files.writeString(ingestor.logFile(), "{\"v\":1,\"not\":\"an event\n", StandardCharsets.UTF_8,
                    StandardOpenOption.APPEND);
            new Learner(home).append(Learner.finished(ITEM, "PASSED"));
            ingestor.requestRun();

            Await.until(WAIT, () -> !warningsOf(log).isEmpty(), "a warning for the corrupt line");
            assertThat(warningsOf(log)).first().asString()
                    .containsPattern("skipped corrupt line \\d+ of .+events\\.jsonl: not valid JSON")
                    .contains(home.getFileName().resolve("events.jsonl").toString())
                    .doesNotContain(System.getProperty("user.home"));
        }
    }

    /** Another server of the same test run that warns first does not change what this server's test reads. */
    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-04")
    void aSkippedLineIsReadFromThisServerWhenAnotherServerWarnsFirst(@TempDir Path otherHome) throws Exception {
        Ingestor other = serverOf(otherHome);
        try {
            other.afterPropertiesSet();
            try (LogLines log = LogLines.of(Ingestor.class)) {
                emptyTheLogOf(other, otherHome, log);
                long linesBefore = ingestor.stats().linesRead();
                new Learner(home).append(Learner.finished(ITEM, "PASSED"));
                Files.writeString(ingestor.logFile(), "{\"v\":1,\"not\":\"an event\n", StandardCharsets.UTF_8,
                        StandardOpenOption.APPEND);
                new Learner(home).append(Learner.finished(ITEM, "PASSED"));
                ingestor.requestRun();

                Await.until(WAIT, () -> !warningsOf(log).isEmpty(), "a warning for the corrupt line");
                assertThat(warningsOf(log)).first().asString()
                        .containsPattern("skipped corrupt line \\d+ of .+events\\.jsonl: not valid JSON")
                        .contains(home.getFileName().resolve("events.jsonl").toString())
                        .doesNotContain(System.getProperty("user.home"));
                // The batch line is written after the warning; without this wait the next test could read it.
                Await.until(WAIT, () -> ingestor.stats().linesRead() >= linesBefore + 2, "the two valid lines read");
            }
        } finally {
            other.destroy();
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-06")
    void eachIngestedGradedItemIsOneInfoLineWithItsVerdictCount() {
        TestFinished graded = Learner.finished(ITEM, "FAILED", Learner.caught("bug-answers-200"),
                Learner.escaped("bug-answers-404", "Look past the status."));
        try (LogLines log = LogLines.of(Ingestor.class)) {
            new Learner(home).append(graded);
            ingestor.requestRun();

            String expected = "event.ingested type=test.finished id=" + graded.id() + " item=" + ITEM
                    + " status=FAILED bugs=2";
            Await.until(WAIT, () -> log.at(Level.INFO).contains(expected), "the ingested line of " + graded.id());
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-06")
    void theFirstReadOfTheWholeLogIsOneInfoLineWithItsCounts(@TempDir Path otherHome) throws Exception {
        List<TestFinished> old = threeResultsAndOneOfThemTwice(otherHome);
        Ingestor other = serverOf(otherHome);
        try (LogLines log = LogLines.of(Ingestor.class)) {
            other.afterPropertiesSet();

            assertOneLineForTheWholeLog(log, otherHome, old);
        } finally {
            other.destroy();
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-06")
    void aRebuildIsOneInfoLineWithItsCountsAndNoLinePerOldEvent(@TempDir Path otherHome) throws Exception {
        List<TestFinished> old = threeResultsAndOneOfThemTwice(otherHome);
        Ingestor other = serverOf(otherHome);
        try {
            other.afterPropertiesSet();
            try (LogLines log = LogLines.of(Ingestor.class)) {
                other.changeLog(() -> old, WAIT);

                assertOneLineForTheWholeLog(log, otherHome, old);
            }
        } finally {
            other.destroy();
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-09")
    void aRefusedResetIsLoggedOnceAsOneWarningWithNoHomePath() throws IOException {
        new Learner(home).append(Learner.finished(ITEM, "PASSED"));
        // A file where the archive folder goes makes the move fail, so the reset is refused and nothing moves.
        Path blocker = Files.writeString(home.resolve("archive"), "not a folder");
        try (LogLines log = LogLines.of(ProgressController.class)) {
            int status = Learner.post(port, "/api/progress/reset", "{}").statusCode();

            assertThat(status).as("reset status").isEqualTo(503);
            assertThat(log.lines()).as("lines of the refused reset").singleElement()
                    .satisfies(line -> assertThat(line.getLevel()).as("level").isEqualTo(Level.WARN))
                    .extracting(ILoggingEvent::getFormattedMessage).asString()
                    .startsWith("reset refused: ").doesNotContain(System.getProperty("user.home"));
        } finally {
            Files.delete(blocker);
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-10")
    void theFileHoldsTheLineWithTheHomeNameAndSecretMaskedAndTheEventIdKept() {
        String eventId = Event.newId();
        String userHome = System.getProperty("user.home");
        String userName = System.getProperty("user.name");

        LOG.warn("mask check {} read {}{}notes.txt for {} with password=hunter2-{}", eventId, userHome,
                File.separator, userName, eventId.substring(0, 8));
        LOG.warn("mask check with a cause {}", eventId,
                new IllegalStateException("could not read " + userHome + File.separator + "x, token=zz9-" + eventId));

        Await.until(WAIT, () -> kalinkaLog().contains("mask check with a cause " + eventId),
                "the lines in kalinka.log");
        String file = kalinkaLog();
        assertThat(file).as("kalinka.log")
                .contains("mask check " + eventId + " read ~" + File.separator + "notes.txt for [masked]"
                        + " with password=[masked]")
                .contains("java.lang.IllegalStateException: could not read ~" + File.separator + "x, token=[masked]")
                .doesNotContain("hunter2-" + eventId.substring(0, 8), "zz9-" + eventId);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-11")
    void theFileRollsAtFiveMegabytesAndKeepsFiveFiles() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        RollingFileAppender<ILoggingEvent> file = (RollingFileAppender<ILoggingEvent>) context
                .getLogger(Logger.ROOT_LOGGER_NAME).getAppender("KALINKA_FILE");

        FixedWindowRollingPolicy rolling = (FixedWindowRollingPolicy) file.getRollingPolicy();
        SizeBasedTriggeringPolicy<ILoggingEvent> size = (SizeBasedTriggeringPolicy<ILoggingEvent>) file
                .getTriggeringPolicy();
        assertThat(Path.of(file.getFile())).as("live file").isEqualTo(logFolder().resolve("kalinka.log"));
        assertThat(rolling.getMinIndex()).as("first rolled index").isEqualTo(1);
        assertThat(rolling.getMaxIndex()).as("last rolled index").isEqualTo(4);
        assertThat(size.getMaxFileSize().getSize()).as("size of one file").isEqualTo(5L * 1024 * 1024);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-13")
    void aLineOfTheCoreLibraryReachesTheFile() {
        String eventId = Event.newId();

        System.getLogger("academy.core").log(System.Logger.Level.WARNING, "bridge check " + eventId);

        Await.until(WAIT, () -> kalinkaLog().contains("academy.core - bridge check " + eventId),
                "the core line in kalinka.log");
    }

    private Ingestor serverOf(Path serverHome) {
        return new Ingestor(new AcademyHome(serverHome, AcademyHome.Source.SYSTEM_PROPERTY), properties, json,
                catalog, clock);
    }

    private static List<TestFinished> threeResultsAndOneOfThemTwice(Path serverHome) {
        List<TestFinished> results = List.of(Learner.finished(ITEM, "FAILED"), Learner.finished(ITEM, "PASSED"),
                Learner.finished(ITEM, "PASSED"));
        Learner learner = new Learner(serverHome);
        results.forEach(learner::append);
        learner.append(results.getFirst());
        return results;
    }

    private static void assertOneLineForTheWholeLog(LogLines log, Path serverHome, List<TestFinished> old) {
        String folder = serverHome.getFileName().toString();
        List<String> lines = log.at(Level.INFO);
        assertThat(lines.stream().filter(line -> old.stream().map(TestFinished::id).anyMatch(line::contains)))
                .as("lines that name one old event").isEmpty();
        assertThat(lines.stream().filter(line -> line.contains(folder) && line.contains(" read from the start: ")))
                .as("lines for the read of the whole log").singleElement().asString()
                .endsWith(" read from the start: applied=3 duplicates=1 unknownTypes=0")
                .doesNotContain(System.getProperty("user.home"));
    }

    // The other server reads one event, then finds its log empty, as when its home is deleted, and warns.
    private static void emptyTheLogOf(Ingestor other, Path otherHome, LogLines log) throws IOException {
        new Learner(otherHome).append(Learner.finished(ITEM, "PASSED"));
        other.requestRun();
        Await.until(WAIT, () -> other.stats().linesRead() == 1, "the other server's event");
        Files.writeString(other.logFile(), "", StandardCharsets.UTF_8);
        other.requestRun();
        Await.until(WAIT, () -> !warningsNaming(otherHome, log).isEmpty(), "the other server's warning");
        // The rebuild is over, so nothing holds a file in the folder JUnit deletes after the test.
        Await.until(WAIT, () -> other.stats().rebuilds() == 1, "the other server's rebuild");
    }

    private static List<String> warningsOf(LogLines log) {
        return warningsNaming(home, log);
    }

    // Every server in the test JVM writes to the same logger; the home folder's name tells whose line it is.
    private static List<String> warningsNaming(Path serverHome, LogLines log) {
        String folder = serverHome.getFileName().toString();
        return log.at(Level.WARN).stream().filter(line -> line.contains(folder)).toList();
    }

    private static List<String> batchLines(LogLines log) {
        return log.at(Level.DEBUG).stream().filter(line -> line.startsWith("ingest batch:")).toList();
    }

    private static Path logFolder() {
        return Path.of(System.getProperty(LogFolder.PROPERTY)).toAbsolutePath();
    }

    // The live file and any rolled one, so a roll during the test cannot hide a line.
    private static String kalinkaLog() {
        try (Stream<Path> files = Files.list(logFolder())) {
            return files.filter(file -> file.getFileName().toString().matches("kalinka(\\.\\d)?\\.log"))
                    .map(ServerLogTest::read).reduce("", String::concat);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}

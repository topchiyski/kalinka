package academy.server.progress;

import academy.core.event.Event;
import academy.core.event.EventJson;
import academy.core.event.LessonViewed;
import academy.core.event.ProgressReset;
import academy.core.event.TestFinished;
import academy.server.Await;
import academy.server.Learner;
import academy.server.Servers;
import academy.server.SseClient;
import academy.server.ingest.Ingestor;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reset with archive and its undo over real HTTP (TEST-CONDITION-API-11 to TEST-CONDITION-API-16). Each test starts its
 * own server on a new academy home; TEST-CONDITION-API-13 appends from a second JVM while the reset runs.
 */
class ResetFlowIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String ARCHIVE_NAME =
            "events-\\d{4}-\\d{2}-\\d{2}T\\d{2}-\\d{2}-\\d{2}\\.\\d{3}Z(-\\d+)?\\.jsonl";
    private static final String ZERO_STATE_START = "{\"items\":[],\"counts\":{\"events\":0,\"items\":0},";
    private static final Duration WAIT = Duration.ofSeconds(10);

    @TempDir
    Path home;

    @TestCase("TEST-CONDITION-API-11")
    @Test
    void aResetMovesTheLogToTheArchiveAndStartsANewLogWithOnlyTheResetLine() throws IOException {
        try (ConfigurableApplicationContext server = Servers.start(home)) {
            int port = Servers.port(server);
            appendThreeResults(server);
            byte[] logBefore = Files.readAllBytes(log());

            HttpResponse<String> answer = Learner.post(port, "/api/progress/reset", "");

            assertThat(answer.statusCode()).as("reset answer " + answer.body()).isEqualTo(200);
            String archive = JSON.readTree(answer.body()).get("archive").stringValue();
            assertThat(archive).as("archive name").matches(ARCHIVE_NAME);
            assertThat(Files.readAllBytes(archiveFolder().resolve(archive)))
                    .as("the archive is the old log, byte for byte").isEqualTo(logBefore);
            List<Event> newLog = events(log());
            assertThat(newLog).as("the new log").singleElement().isInstanceOf(ProgressReset.class);
            assertThat(((ProgressReset) newLog.getFirst()).archive()).as("the reset line names the archive")
                    .contains(archive);
            assertThat(Learner.get(port, "/api/progress")).as("progress after the reset").startsWith(ZERO_STATE_START);
        }
    }

    @TestCase("TEST-CONDITION-API-12")
    @Test
    void twoResetsInARowMakeTwoArchivesAndOverwriteNothing() throws IOException {
        try (ConfigurableApplicationContext server = Servers.start(home)) {
            int port = Servers.port(server);
            appendThreeResults(server);
            byte[] logBefore = Files.readAllBytes(log());

            String first = postReset(port);
            byte[] firstResetLog = Files.readAllBytes(log());
            String second = postReset(port);

            assertThat(second).as("second archive name").isNotEqualTo(first).matches(ARCHIVE_NAME);
            assertThat(files(archiveFolder())).as("archive folder").containsOnlyKeys(first, second);
            assertThat(Files.readAllBytes(archiveFolder().resolve(first))).as("first archive, unchanged")
                    .isEqualTo(logBefore);
            assertThat(Files.readAllBytes(archiveFolder().resolve(second))).as("second archive, the first reset's log")
                    .isEqualTo(firstResetLog);
        }
    }

    @TestCase("TEST-CONDITION-API-13")
    @Test
    @Timeout(value = 180, unit = TimeUnit.SECONDS)
    void aResetWhileAnotherProcessAppendsKeepsEveryEventInExactlyOneFile(@TempDir Path signals) throws Exception {
        int count = 20_000;
        Path ready = signals.resolve("ready");
        Path go = signals.resolve("go");
        try (ConfigurableApplicationContext server = Servers.start(home)) {
            int port = Servers.port(server);
            Process child = startAppendingLearner(home, count, ready, go);
            try {
                Await.until(Duration.ofSeconds(60), () -> Files.exists(ready) || !child.isAlive(),
                        "the child JVM started");
                Files.writeString(go, "go");
                Await.until(Duration.ofSeconds(60), () -> lineCount(log()) >= 200 || !child.isAlive(),
                        "the child JVM appended its first events");

                HttpResponse<String> answer = Learner.post(port, "/api/progress/reset", "");

                assertThat(child.waitFor(120, TimeUnit.SECONDS)).as("the child JVM finished").isTrue();
                assertThat(child.exitValue()).as("the child JVM's appends all WRITTEN; output: "
                        + new String(child.getInputStream().readAllBytes(), StandardCharsets.UTF_8)).isZero();
                assertThat(answer.statusCode()).as("reset answer " + answer.body()).isEqualTo(200);
            } finally {
                child.descendants().forEach(ProcessHandle::destroyForcibly);
                child.destroyForcibly();
            }
        }

        List<Path> archives = files(archiveFolder()).keySet().stream().map(archiveFolder()::resolve).toList();
        List<String> archived = childItems(archives);
        List<String> afterReset = childItems(List.of(log()));
        List<String> everyChildItem = Stream.concat(archived.stream(), afterReset.stream()).toList();
        assertThat(everyChildItem).as("the child's events over every file").hasSize(count).doesNotHaveDuplicates();
        assertThat(everyChildItem).as("the first and the last event")
                .contains("child-00000", "child-%05d".formatted(count - 1));
        assertThat(archived).as("events archived by the reset, so the appends really overlapped it").isNotEmpty();
        assertThat(afterReset).as("events in the new log, so the appends really overlapped the reset").isNotEmpty();
        assertThat(events(log())).as("reset lines in the new log")
                .filteredOn(event -> event instanceof ProgressReset).hasSize(1);
    }

    @TestCase("TEST-CONDITION-API-14")
    @Test
    void anUndoRightAfterAResetBringsBackTheEarlierProgressExactly() throws IOException {
        try (ConfigurableApplicationContext server = Servers.start(home)) {
            int port = Servers.port(server);
            appendThreeResults(server);
            byte[] logBefore = Files.readAllBytes(log());
            String progressBefore = Learner.get(port, "/api/progress");
            String archive = postReset(port);
            long rebuildsBefore = server.getBean(Ingestor.class).stats().rebuilds();

            HttpResponse<String> answer;
            try (SseClient client = SseClient.connect(port, null)) {
                answer = Learner.post(port, "/api/progress/undo-reset", "");
                assertThat(client.next(WAIT).name()).as("open pages are told to fetch again").isEqualTo("resync");
            }

            assertThat(answer.statusCode()).as("undo answer " + answer.body()).isEqualTo(200);
            assertThat(JSON.readTree(answer.body()).get("restored").stringValue()).isEqualTo(archive);
            assertThat(Files.readAllBytes(log())).as("the log, byte for byte").isEqualTo(logBefore);
            assertThat(Learner.get(port, "/api/progress")).as("progress after the undo").isEqualTo(progressBefore);
            assertThat(server.getBean(Ingestor.class).stats().rebuilds())
                    .as("the longer log was read again from the start, not from the old offset")
                    .isEqualTo(rebuildsBefore + 1);
            assertThat(files(archiveFolder())).as("the reset's log is kept as an archive; nothing is deleted")
                    .hasSize(1).doesNotContainKey(archive);
        }
    }

    @TestCase("TEST-CONDITION-API-15")
    @Test
    void anUndoAfterANewResultIsRefusedAndChangesNothing() throws IOException {
        try (ConfigurableApplicationContext server = Servers.start(home)) {
            int port = Servers.port(server);
            appendThreeResults(server);
            String archive = postReset(port);
            TestFinished afterReset = Learner.finished("rest-assured/02-response-bodies/exercise-1", "PASSED");
            new Learner(home).append(afterReset);
            Learner.notify(port, afterReset.id());
            Ingestor ingestor = server.getBean(Ingestor.class);
            Await.until(WAIT, () -> ingestor.progress().counts().events() == 1, "the new result ingested");
            Map<String, String> filesBefore = everyFile();
            String progressBefore = Learner.get(port, "/api/progress");

            HttpResponse<String> answer = Learner.post(port, "/api/progress/undo-reset", "");

            assertThat(answer.statusCode()).as("undo answer " + answer.body()).isEqualTo(409);
            assertThat(JSON.readTree(answer.body()).get("message").stringValue()).contains(archive)
                    .endsWith("Nothing was changed.");
            assertThat(everyFile()).as("every file in the home").containsExactlyEntriesOf(filesBefore);
            assertThat(Learner.get(port, "/api/progress")).as("progress").isEqualTo(progressBefore);
        }
    }

    @TestCase("TEST-CONDITION-API-16")
    @Test
    void anUndoOfAnUndoIsRefused() throws IOException {
        try (ConfigurableApplicationContext server = Servers.start(home)) {
            int port = Servers.port(server);
            appendThreeResults(server);
            postReset(port);
            assertThat(Learner.post(port, "/api/progress/undo-reset", "").statusCode()).as("first undo")
                    .isEqualTo(200);
            Map<String, String> filesBefore = everyFile();

            HttpResponse<String> answer = Learner.post(port, "/api/progress/undo-reset", "");

            assertThat(answer.statusCode()).as("second undo answer " + answer.body()).isEqualTo(409);
            assertThat(JSON.readTree(answer.body()).get("message").stringValue())
                    .isEqualTo("There is no reset to undo. Nothing was changed.");
            assertThat(everyFile()).as("every file in the home").containsExactlyEntriesOf(filesBefore);
        }
    }

    private void appendThreeResults(ConfigurableApplicationContext server) {
        TestFinished[] results = {
                Learner.finished("rest-assured/01-first-request/exercise-1", "FAILED",
                        Learner.escaped("v1", "Look at the body.")),
                Learner.finished("rest-assured/01-first-request/exercise-1", "PASSED", Learner.caught("v1")),
                Learner.finished("rest-assured/02-response-bodies/exercise-1", "PASSED", Learner.caught("v2"))};
        new Learner(home).append(results);
        Learner.notify(Servers.port(server), results[2].id());
        Ingestor ingestor = server.getBean(Ingestor.class);
        Await.until(WAIT, () -> ingestor.progress().counts().events() == 3, "three results ingested");
    }

    private Path log() {
        return home.resolve("events.jsonl");
    }

    private Path archiveFolder() {
        return home.resolve("archive");
    }

    private String postReset(int port) {
        HttpResponse<String> answer = Learner.post(port, "/api/progress/reset", "");
        assertThat(answer.statusCode()).as("reset answer " + answer.body()).isEqualTo(200);
        return JSON.readTree(answer.body()).get("archive").stringValue();
    }

    private Map<String, String> everyFile() throws IOException {
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> paths = Files.walk(home)) {
            for (Path file : paths.filter(Files::isRegularFile).toList()) {
                files.put(home.relativize(file).toString(), Files.readString(file, StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    private static Map<String, String> files(Path folder) throws IOException {
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> paths = Files.list(folder)) {
            for (Path file : paths.toList()) {
                files.put(file.getFileName().toString(), Files.readString(file, StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    private static List<String> childItems(List<Path> files) throws IOException {
        List<String> items = new ArrayList<>();
        for (Path file : files) {
            for (Event event : events(file)) {
                if (event instanceof LessonViewed viewed) {
                    items.add(viewed.item());
                }
            }
        }
        return items;
    }

    private static List<Event> events(Path file) throws IOException {
        List<Event> events = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (EventJson.parse(line) instanceof EventJson.Parsed.Valid valid) {
                events.add(valid.event());
            } else {
                throw new AssertionError("a line that is not a whole event in " + file + ": " + line);
            }
        }
        return events;
    }

    private static long lineCount(Path file) {
        try {
            return Files.exists(file) ? Files.readAllLines(file, StandardCharsets.UTF_8).size() : 0;
        } catch (IOException _) {
            return 0; // the file is being moved by the reset; the next poll reads it again
        }
    }

    private static Process startAppendingLearner(Path home, int count, Path ready, Path go) throws IOException {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        // Failsafe runs with useManifestOnlyJar=false (root pom), so the class path holds the test classes.
        List<String> command = List.of(java, "-cp", System.getProperty("java.class.path"),
                AppendingLearner.class.getName(), home.toString(), Integer.toString(count), ready.toString(),
                go.toString());
        return new ProcessBuilder(command).redirectErrorStream(true).start();
    }
}

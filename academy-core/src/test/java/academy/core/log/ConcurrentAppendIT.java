package academy.core.log;

import academy.core.event.Envelope;
import academy.core.event.Event;
import academy.core.event.EventJson;
import academy.core.event.LessonViewed;
import academy.core.redact.Redactor;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "Concurrent appends" of docs/testing/test-design/event-log-and-home.md, TEST-CONDITION-LOG-10 and
 * TEST-CONDITION-LOG-11.
 */
class ConcurrentAppendIT {

    @TempDir
    Path tmp;

    @Test
    @Timeout(value = 120, unit = TimeUnit.SECONDS)
    @TestCase("TEST-CONDITION-LOG-10")
    void twoJvmProcessesAppend1000EventsEachWithoutPartialOrLostLines() throws Exception {
        Path home = tmp.resolve("home");
        Path go = tmp.resolve("go");
        List<Process> workers = new ArrayList<>();
        try {
            for (String name : List.of("A", "B")) {
                workers.add(ChildJvm.start(AppendWorker.class, tmp.resolve(name + ".out"), home.toString(), name, "1000",
                        tmp.resolve(name + ".ready").toString(), go.toString()));
            }
            for (int index = 0; index < workers.size(); index++) {
                assertThat(ChildJvm.awaitFile(tmp.resolve(List.of("A", "B").get(index) + ".ready"), workers.get(index),
                        Duration.ofSeconds(60)))
                        .as("worker %s started", List.of("A", "B").get(index)).isTrue();
            }
            Files.writeString(go, "go");
            for (Process worker : workers) {
                assertThat(worker.waitFor(90, TimeUnit.SECONDS)).as("worker finished").isTrue();
                assertThat(worker.exitValue()).as("worker exit code, output in %s", tmp).isZero();
            }
        } finally {
            ChildJvm.destroy(workers);
        }

        String text = Files.readString(home.resolve("events.jsonl"), StandardCharsets.UTF_8);
        assertThat(text).endsWith("\n");
        List<String> lines = text.lines().toList();
        assertThat(lines).hasSize(2_000);
        List<LessonViewed> events = new ArrayList<>();
        for (String line : lines) {
            EventJson.Parsed parsed = EventJson.parse(line);
            assertThat(parsed).as("line parses: %s", line).isInstanceOf(EventJson.Parsed.Valid.class);
            events.add((LessonViewed) ((EventJson.Parsed.Valid) parsed).event());
        }
        assertThat(events.stream().map(Event::id).collect(Collectors.toSet())).hasSize(2_000);
        for (String name : List.of("A", "B")) {
            List<String> own = events.stream().filter(event -> event.envelope().session().equals(name))
                    .map(LessonViewed::item).toList();
            assertThat(own).hasSize(1_000);
            assertThat(own).isSorted();
            assertThat(own.getFirst()).isEqualTo(name + "-00000");
            assertThat(own.getLast()).isEqualTo(name + "-00999");
        }
        List<String> warnings = new ArrayList<>();
        assertThat(new EventLogReader(home, warnings::add).readAll()).hasSize(2_000);
        assertThat(warnings).isEmpty();
        int switches = switches(events);
        System.out.println("TEST-CONDITION-LOG-10 writer switches between A and B: " + switches);
        assertThat(switches).as("the two processes' appends interleave, so they really overlapped").isGreaterThan(1);
    }

    @Test
    @Timeout(value = 120, unit = TimeUnit.SECONDS)
    @TestCase("TEST-CONDITION-LOG-11")
    void eightThreadsAppend500EventsEachThroughSeveralInstancesOnOneFile() throws Exception {
        Path home = tmp.resolve("home");
        int threads = 8;
        int perThread = 500;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Map<AppendResult, Integer> results = new ConcurrentHashMap<>();
        List<String> warnings = new CopyOnWriteArrayList<>();
        // Several instances on one file: the in-JVM lock must hold per file, not per instance.
        List<EventLog> logs = new ArrayList<>();
        for (int instance = 0; instance < 4; instance++) {
            logs.add(new EventLog(home, Duration.ofSeconds(60), warnings::add, new Redactor(null)));
        }
        for (int thread = 0; thread < threads; thread++) {
            EventLog log = logs.get(thread % logs.size());
            String name = "T" + thread;
            Thread.ofPlatform().name(name).start(() -> {
                try {
                    start.await();
                    for (int number = 0; number < perThread; number++) {
                        results.merge(log.append(new LessonViewed(Envelope.now("it", name),
                                "%s-%05d".formatted(name, number))), 1, Integer::sum);
                    }
                } catch (Throwable failure) { // the worker thread boundary: the test thread asserts on every failure
                    failures.add(failure);
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertThat(done.await(100, TimeUnit.SECONDS)).isTrue();

        assertThat(failures).as("no OverlappingFileLockException or any other exception").isEmpty();
        assertThat(results).containsExactly(Map.entry(AppendResult.WRITTEN, threads * perThread));
        assertThat(warnings).isEmpty();
        List<String> lines = Files.readAllLines(home.resolve("events.jsonl"));
        assertThat(lines).hasSize(4_000);
        assertThat(lines).allSatisfy(line ->
                assertThat(EventJson.parse(line)).isInstanceOf(EventJson.Parsed.Valid.class));
        List<Event> events = new EventLogReader(home, warnings::add).readAll();
        Set<String> ids = new HashSet<>(events.stream().map(Event::id).toList());
        assertThat(ids).hasSize(4_000);
    }

    static int switches(List<LessonViewed> events) {
        int switches = 0;
        for (int index = 1; index < events.size(); index++) {
            if (!events.get(index).envelope().session().equals(events.get(index - 1).envelope().session())) {
                switches++;
            }
        }
        return switches;
    }
}

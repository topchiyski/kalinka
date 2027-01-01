package academy.junit;

import academy.core.log.EventLog;
import academy.core.redact.Redactor;
import academy.junit.fixtures.OverheadLessons;
import academy.junit.spi.ServerUrl;
import academy.testkit.TestCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;

import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PERFORMANCE-05 (performance.md): the overhead the listener adds to each test. Method: the same lesson
 * tests (OverheadLessons, 25 tests) with and without the listener registered, through a nested
 * Launcher. A timing listener, registered first, stamps each test's start; a test's cycle time
 * runs from its start to the next test's start (or its class finishing), so it includes all the
 * listener's work for that test. Per-test overhead = a cycle with the listener minus the median
 * cycle without it. 10 warm-up runs per side are not measured; then 40 rounds of one run without
 * and one with, which gives 1,000 measured lesson tests per scenario. Pass: p95 under 50 ms
 * (proposed). Nightly: Failsafe in the extended profile.
 */
@Tag("extended")
class ListenerOverheadIT {

    static final int WARM_UP_RUNS = 10;
    static final int MEASURED_ROUNDS = 40;
    static final int TESTS_PER_RUN = 25;
    static final double LIMIT_MS = 50.0;

    enum Scenario {
        SERVER_UP("server stub up (204)"),
        SERVER_DOWN("server down (closed port)");

        final String label;

        Scenario(String label) {
            this.label = label;
        }
    }

    /** Stamps the start of each test and the end of the class, so each test gets a cycle time. */
    private static final class CycleTimer implements TestExecutionListener {
        final List<Long> cyclesNanos = new ArrayList<>();
        private long lastStart = -1;

        @Override
        public void executionStarted(TestIdentifier node) {
            if (node.isTest()) {
                long now = System.nanoTime();
                if (lastStart >= 0) {
                    cyclesNanos.add(now - lastStart);
                }
                lastStart = now;
            }
        }

        @Override
        public void executionFinished(TestIdentifier node, TestExecutionResult result) {
            if (!node.isTest() && node.getSource().filter(ClassSource.class::isInstance).isPresent() && lastStart >= 0) {
                cyclesNanos.add(System.nanoTime() - lastStart);
                lastStart = -1;
            }
        }
    }

    @TempDir
    Path home;

    String previousUrl;

    /** The lessons call no server, so the engine never looks for one: the cycles measure the listener only. */
    @BeforeEach
    void pointTheEngineAtNoServer() {
        previousUrl = System.getProperty(ServerUrl.PROPERTY);
        System.setProperty(ServerUrl.PROPERTY, "http://127.0.0.1:" + StubServer.closedPort());
    }

    @AfterEach
    void restoreTheServerUrl() {
        if (previousUrl == null) {
            System.clearProperty(ServerUrl.PROPERTY);
        } else {
            System.setProperty(ServerUrl.PROPERTY, previousUrl);
        }
    }

    @ParameterizedTest
    @EnumSource(Scenario.class)
    @TestCase("PERFORMANCE-05")
    void theListenerAddsUnderFiftyMillisecondsPerTestAtP95(Scenario scenario, TestReporter reporter) {
        List<String> warnings = new CopyOnWriteArrayList<>();
        StubServer server = scenario == Scenario.SERVER_UP ? StubServer.start() : null;
        String url = server != null ? server.url() : "http://127.0.0.1:" + StubServer.closedPort();
        try {
            HttpNotifier notifier = new HttpNotifier(() -> Optional.of(url), warnings::add);
            EventLog log = new EventLog(home, EventLog.DEFAULT_LOCK_BUDGET, warnings::add, Redactor.forCurrentUser());

            for (int warmUp = 0; warmUp < WARM_UP_RUNS; warmUp++) {
                run(null);
                run(new AcademyListener(log, notifier, Clock.systemUTC(), warnings::add));
            }
            List<Long> without = new ArrayList<>();
            List<Long> with = new ArrayList<>();
            for (int round = 0; round < MEASURED_ROUNDS; round++) {
                without.addAll(run(null));
                with.addAll(run(new AcademyListener(log, notifier, Clock.systemUTC(), warnings::add)));
            }

            double baselineMedianMs = percentile(toMillis(without), 0.50);
            double[] overhead = toMillis(with);
            for (int index = 0; index < overhead.length; index++) {
                overhead[index] -= baselineMedianMs;
            }
            double p50 = percentile(overhead, 0.50);
            double p95 = percentile(overhead, 0.95);
            double max = Arrays.stream(overhead).max().orElseThrow();
            String row = String.format(java.util.Locale.ROOT,
                    "PERFORMANCE-05 | %s | tests measured %d | p50 %.3f ms | p95 %.3f ms | max %.3f ms"
                            + " | baseline median %.3f ms",
                    scenario.label, overhead.length, p50, p95, max, baselineMedianMs);
            System.out.println(row);
            reporter.publishEntry("PERFORMANCE-05", row);

            int written = (WARM_UP_RUNS + MEASURED_ROUNDS) * TESTS_PER_RUN;
            assertThat(WrittenEvents.lines(home)).as("every lesson test wrote its event").hasSize(written);
            if (server != null) {
                notifier.awaitInFlight(java.time.Duration.ofSeconds(5));
                assertThat(server.requestsTo("/api/events/notify")).hasSize(written);
                assertThat(warnings).isEmpty();
            } else {
                assertThat(warnings).as("one unreachable warning per notifier").hasSize(1);
            }
            assertThat(overhead.length).isGreaterThanOrEqualTo(1_000);
            assertThat(p95).as("PERFORMANCE-05 p95 overhead per test in ms, " + scenario.label).isLessThan(LIMIT_MS);
        } finally {
            if (server != null) {
                server.close();
            }
        }
    }

    private static List<Long> run(AcademyListener listener) {
        CycleTimer timer = new CycleTimer();
        List<TestExecutionListener> listeners = listener == null ? List.of(timer) : List.of(timer, listener);
        LaunchOutcome outcome = NestedLauncher.run(listeners, OverheadLessons.class);
        assertThat(outcome.tests).hasSize(TESTS_PER_RUN)
                .allSatisfy(test -> assertThat(test.status()).isEqualTo(TestExecutionResult.Status.SUCCESSFUL));
        assertThat(timer.cyclesNanos).hasSize(TESTS_PER_RUN);
        return timer.cyclesNanos;
    }

    private static double[] toMillis(List<Long> nanos) {
        return nanos.stream().mapToDouble(nano -> nano / 1_000_000.0).toArray();
    }

    /** Nearest-rank percentile. */
    static double percentile(double[] values, double fraction) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        int rank = (int) Math.ceil(fraction * sorted.length);
        return sorted[Math.max(0, rank - 1)];
    }
}

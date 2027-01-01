package academy.junit.grading;

import academy.junit.StubServer;
import academy.junit.fixtures.FixtureLessons;
import academy.junit.fixtures.VerdictsAfterTheLastRow;
import academy.junit.spi.ServerUrl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.TestExecutionResult.Status;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherConfig;
import org.junit.platform.launcher.core.LauncherFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static academy.junit.spi.BugReportKeys.entry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectUniqueId;
import static org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder.request;

/**
 * How JUnit runs a parameterized test, pinned where the grading engine relies on it: selected by
 * its template ID it runs every row as a child of the template, and a resource in the template's
 * store closes after the last row, early enough to publish on the template and fail it.
 */
class ParameterizedTestLifecycleTest {

    static final UniqueId ONE_FAILING_ROW = templateOf(FixtureLessons.ParameterizedOneFailingRow.class);
    static final UniqueId GRADED_AFTER_THE_LAST_ROW =
            templateOf(FixtureLessons.ParameterizedGradedAfterTheLastRow.class);

    static UniqueId templateOf(Class<?> lesson) {
        return UniqueId.forEngine("junit-jupiter").append("class", lesson.getName())
                .append("test-template", "rows(int)");
    }

    static UniqueId row(UniqueId template, int number) {
        return template.append("test-template-invocation", "#" + number);
    }

    /** One thing the run reported about a node: its finish or a report entry published on it. */
    record Seen(String what, UniqueId node, Optional<TestExecutionResult> ended, Map<String, String> entry) {
    }

    /** Everything a run reported, in order, with the parent of every finished node. */
    private static final class Recorder implements TestExecutionListener {

        final List<Seen> seen = new ArrayList<>();
        final List<UniqueId> childrenOfTheTemplate = new ArrayList<>();
        private final UniqueId template;

        Recorder(UniqueId template) {
            this.template = template;
        }

        @Override
        public synchronized void executionFinished(TestIdentifier node, TestExecutionResult ended) {
            seen.add(new Seen("finished", node.getUniqueIdObject(), Optional.of(ended), Map.of()));
            if (node.getParentIdObject().filter(template::equals).isPresent()) {
                childrenOfTheTemplate.add(node.getUniqueIdObject());
            }
        }

        @Override
        public synchronized void reportingEntryPublished(TestIdentifier node, ReportEntry entry) {
            seen.add(new Seen("entry", node.getUniqueIdObject(), Optional.empty(), entry.getKeyValuePairs()));
        }

        TestExecutionResult finished(UniqueId node) {
            return seen.stream().filter(sighting -> sighting.node().equals(node))
                    .flatMap(sighting -> sighting.ended().stream()).findFirst().orElseThrow();
        }

        List<String> aroundTheTemplate() {
            return seen.stream()
                    .filter(sighting -> sighting.node().equals(template)
                            || childrenOfTheTemplate.contains(sighting.node()))
                    .map(sighting -> sighting.what() + " " + sighting.node().getLastSegment().getValue())
                    .toList();
        }
    }

    String previousUrl;

    /** The fixture lessons call no server, so the engine never looks for one on the default address. */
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

    static Recorder runTheTemplate(UniqueId template) {
        Recorder recorder = new Recorder(template);
        LauncherFactory.create(LauncherConfig.builder().enableTestExecutionListenerAutoRegistration(false).build())
                .execute(request().selectors(selectUniqueId(template)).build(), recorder);
        return recorder;
    }

    @Test
    void selectingTheTemplateRunsEveryRowAsItsChildInOrder() {
        Recorder run = runTheTemplate(ONE_FAILING_ROW);

        assertThat(run.childrenOfTheTemplate).as("the rows the template ran, in finish order")
                .containsExactly(row(ONE_FAILING_ROW, 1), row(ONE_FAILING_ROW, 2), row(ONE_FAILING_ROW, 3));
        assertThat(run.childrenOfTheTemplate).extracting(id -> run.finished(id).getStatus())
                .containsExactly(Status.SUCCESSFUL, Status.FAILED, Status.SUCCESSFUL);
    }

    @Test
    void theTemplateEndsSuccessfulWhenOneOfItsRowsFails() {
        Recorder run = runTheTemplate(ONE_FAILING_ROW);

        assertThat(run.finished(ONE_FAILING_ROW).getStatus()).as("status of the template whose row 2 failed")
                .isEqualTo(Status.SUCCESSFUL);
    }

    @Test
    void aResourceInTheTemplatesStoreClosesAfterTheLastRowAndPublishesOnTheTemplateBeforeItFinishes() {
        Recorder run = runTheTemplate(GRADED_AFTER_THE_LAST_ROW);

        assertThat(run.aroundTheTemplate()).containsExactly("finished #1", "finished #2", "finished #3",
                "entry rows(int)", "entry rows(int)", "finished rows(int)");
        assertThat(run.seen).filteredOn(sighting -> sighting.what().equals("entry")).extracting(Seen::entry)
                .containsExactly(entry("bug-caught", "CAUGHT", false, null, null),
                        entry("bug-escaped", "ESCAPED", false, "Check the body", null));
    }

    @Test
    void aResourceThatThrowsWhenItClosesFailsTheTemplateWithThatThrowable() {
        Recorder run = runTheTemplate(GRADED_AFTER_THE_LAST_ROW);

        TestExecutionResult template = run.finished(GRADED_AFTER_THE_LAST_ROW);
        assertThat(template.getStatus()).isEqualTo(Status.FAILED);
        assertThat(template.getThrowable()).get().isInstanceOf(AssertionError.class)
                .extracting(Throwable::getMessage).isEqualTo(VerdictsAfterTheLastRow.FAILURE);
    }
}

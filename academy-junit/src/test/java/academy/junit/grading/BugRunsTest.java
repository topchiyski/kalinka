package academy.junit.grading;

import org.junit.jupiter.api.Test;
import org.junit.platform.engine.UniqueId;

import static org.assertj.core.api.Assertions.assertThat;

/** How a bug run finds the test it reruns. */
class BugRunsTest {

    @Test
    void aTestStartedByJupiterIsRerunByTheSameId() {
        UniqueId test = UniqueId.parse("[engine:junit-jupiter]/[class:a.Lesson]/[method:exercise()]");

        assertThat(BugRuns.fromJupiterEngine(test)).isEqualTo(test);
    }

    @Test
    void aTestStartedByASuiteIsRerunFromItsJupiterSegment() {
        UniqueId test = UniqueId.parse("[engine:junit-platform-suite]/[suite:a.AllLessons]"
                + "/[engine:junit-jupiter]/[class:a.Lesson]/[method:exercise()]");

        assertThat(BugRuns.fromJupiterEngine(test))
                .isEqualTo(UniqueId.parse("[engine:junit-jupiter]/[class:a.Lesson]/[method:exercise()]"));
    }

    @Test
    void anIdWithoutAJupiterSegmentGetsJupiterAsItsEngine() {
        UniqueId test = UniqueId.parse("[engine:other]/[class:a.Lesson]/[method:exercise()]");

        assertThat(BugRuns.fromJupiterEngine(test))
                .isEqualTo(UniqueId.parse("[engine:junit-jupiter]/[class:a.Lesson]/[method:exercise()]"));
    }
}

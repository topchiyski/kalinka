package academy.shelf.bug;

import academy.shelf.bug.BugSelector.CorrectBuild;
import academy.shelf.bug.BugSelector.Selected;
import academy.shelf.bug.BugSelector.Unknown;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Which build one request gets from the bug header (TEST-CONDITION-SHELF-03 at the unit level). */
class BugSelectorTest {

    @Test
    void noHeaderIsTheCorrectBuild() {
        assertThat(BugSelector.select(List.of())).isEqualTo(new CorrectBuild());
    }

    @Test
    void aKnownIdSelectsItsBug() {
        assertThat(BugSelector.select(List.of("lesson-01-missing-204")))
                .isEqualTo(new Selected(PlantedBug.LESSON_01_MISSING_204));
    }

    @Test
    void spacesAroundAKnownIdAreIgnored() {
        assertThat(BugSelector.select(List.of("  lesson-01-missing-204 ")))
                .isEqualTo(new Selected(PlantedBug.LESSON_01_MISSING_204));
    }

    @Test
    void anyOtherIdIsUnknownKeptAsSent() {
        assertThat(BugSelector.select(List.of(" Nope "))).as("padded").isEqualTo(new Unknown(" Nope "));
        assertThat(BugSelector.select(List.of("LESSON-01-MISSING-204"))).as("upper case")
                .isEqualTo(new Unknown("LESSON-01-MISSING-204"));
        assertThat(BugSelector.select(List.of(""))).as("empty").isEqualTo(new Unknown(""));
    }

    @Test
    void onlyTheFirstValueCounts() {
        assertThat(BugSelector.select(List.of("nope", "lesson-01-missing-204"))).isEqualTo(new Unknown("nope"));
    }
}

package academy.shelf.bug;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The planted bugs as data: the item each grades, the bugs of an item in catalog order, and IDs
 * of hidden bugs that describe nothing.
 */
class PlantedBugTest {

    @Test
    void aPlantedBugNamesTheItemItGrades() {
        assertThat(PlantedBug.LESSON_01_MISSING_204.item()).isEqualTo("rest-assured/01-first-request/exercise-1");
    }

    @Test
    void theBugsOfAnItemComeInCatalogOrder() {
        assertThat(PlantedBug.of("rest-assured/01-first-request/bad-and-good-example-1"))
                .containsExactly(PlantedBug.LESSON_01_BOOK_GET_500, PlantedBug.LESSON_01_BOOK_GET_TEXT_PLAIN);
    }

    @Test
    void aHiddenBugHasAnIdThatNamesOnlyItsLessonAndANumber() {
        // Lint rule LESSON-RULE-14: a hidden ID is lesson-<lesson number>-hidden-bug-<n>, so the ID gives no hint
        // (GRADER-RULE-5). The lesson part of the item key starts with its two-digit number.
        assertThat(Arrays.stream(PlantedBug.values()).filter(PlantedBug::hidden))
                .as("the hidden bugs")
                .isNotEmpty()
                .allSatisfy(bug -> assertThat(bug.id())
                        .as("the ID of a hidden bug of %s", bug.item())
                        .matches("lesson-" + bug.item().split("/")[1].substring(0, 2) + "-hidden-bug-[1-9][0-9]*"));
    }
}

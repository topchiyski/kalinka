package academy.junit.grading;

import academy.core.AcademyException;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The grading engine's trouble with its own setup is one of Kalinka's exceptions, with the message unchanged. */
class ShelfTroubleTest {

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-27")
    void shelfTroubleIsAnExceptionOfKalinka() {
        ShelfTrouble trouble = new ShelfTrouble(Feedback.noBugs("rest-assured/01-first-request/exercise-1"));

        assertThat(trouble).isInstanceOf(AcademyException.class)
                .hasMessage(Feedback.noBugs("rest-assured/01-first-request/exercise-1"));
    }
}

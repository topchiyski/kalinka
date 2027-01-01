package academy.core;

import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Every exception Kalinka throws on purpose carries a message for the learner, and keeps the failure behind it. */
class AcademyExceptionTest {

    // A subtype as each module declares its own, for example the grading engine's trouble with the Shelf.
    private static final class Trouble extends AcademyException {

        private Trouble(String message) {
            super(message);
        }

        private Trouble(String message, Throwable cause) {
            super(message, cause);
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-27")
    void theMessageIsKeptWordForWord() {
        String message = "Expected the Kalinka server at port 8080, found nothing. Start it with ./academy.";

        Trouble trouble = new Trouble(message);

        assertThat(trouble).hasMessage(message);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-27")
    void theCauseIsKeptBesideTheMessage() {
        IOException refused = new IOException("connection refused");

        Trouble trouble = new Trouble("The server did not answer. Start it with ./academy.", refused);

        assertThat(trouble).hasCause(refused);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-27")
    void aBlankMessageIsRefused() {
        assertThatThrownBy(() -> new Trouble("  ")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("what to do next");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-27")
    void aMissingMessageIsRefusedWithTheSameWords() {
        assertThatThrownBy(() -> new Trouble(null, new IOException("disk full")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("what to do next");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-27")
    void itIsUncheckedSoNoCallerHasToDeclareIt() {
        assertThat(new Trouble("Something went wrong. Run it again.")).isInstanceOf(RuntimeException.class);
    }
}

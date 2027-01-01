package academy.core.console;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** The learner's console line goes out word for word, on the standard output and nowhere else. */
class LearnerConsoleTest {

    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    final ByteArrayOutputStream err = new ByteArrayOutputStream();
    PrintStream previousOut;
    PrintStream previousErr;

    @BeforeEach
    void captureTheConsole() {
        previousOut = System.out;
        previousErr = System.err;
        System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    @AfterEach
    void restoreTheConsole() {
        System.setOut(previousOut);
        System.setErr(previousErr);
    }

    @Test
    void aLineIsShownAsWrittenOnTheStandardOutput() {
        LearnerConsole.show("Lesson 01, exercise 1: 2 of 2 bugs caught");

        assertThat(out.toString(StandardCharsets.UTF_8)).as("standard output")
                .isEqualTo("Lesson 01, exercise 1: 2 of 2 bugs caught" + System.lineSeparator());
        assertThat(err.toString(StandardCharsets.UTF_8)).as("standard error").isEmpty();
    }
}

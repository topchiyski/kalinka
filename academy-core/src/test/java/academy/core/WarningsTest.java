package academy.core;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WarningsTest {

    @Test
    void theDefaultSinkLogsAtWarningToTheAcademyCoreLogger() {
        try (LogCapture capture = new LogCapture()) {
            Warnings.systemLogger().accept("Kalinka: a warning");

            assertThat(capture.messages()).containsExactly("WARNING Kalinka: a warning");
        }
    }
}

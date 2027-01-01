package academy.server.diagnose;

import academy.testkit.TestCase;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.LoggingEvent;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;

/** The two parts of a kalinka.log line that carry text, its message and its exception, reach the file masked. */
class MaskedConvertersTest {

    static final String USER = System.getProperty("user.name");
    static final String HOME = System.getProperty("user.home");

    final Logger logger = (Logger) LoggerFactory.getLogger("academy.diagnose.test");

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-10")
    void theMessageIsMasked() {
        LoggingEvent event = new LoggingEvent(Logger.class.getName(), logger, Level.WARN, "run by {} in {}", null,
                new Object[] {USER, HOME});

        assertThat(new MaskedMessageConverter().convert(event)).isEqualTo("run by " + Masker.MASK + " in ~");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-10")
    void aLineWithoutAMessageWritesNothingForIt() {
        LoggingEvent event = new LoggingEvent(Logger.class.getName(), logger, Level.WARN, null, null, null);

        assertThat(new MaskedMessageConverter().convert(event)).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-10")
    void theWholeCauseChainIsMasked() {
        IllegalStateException failure = new IllegalStateException("cannot read " + HOME,
                new IllegalArgumentException("asked by " + USER));
        LoggingEvent event = new LoggingEvent(Logger.class.getName(), logger, Level.WARN, "failed", failure, null);
        MaskedThrowableConverter converter = new MaskedThrowableConverter();
        converter.start();

        String text = converter.convert(event);

        assertThat(text).contains("IllegalStateException: cannot read ~")
                .contains("IllegalArgumentException: asked by " + Masker.MASK)
                .doesNotContain(HOME);
    }
}

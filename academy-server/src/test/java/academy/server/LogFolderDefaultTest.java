package academy.server;

import academy.testkit.TestCase;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.joran.spi.JoranException;
import ch.qos.logback.core.rolling.RollingFileAppender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Without the log folder property the log setup puts kalinka.log under the temporary folder, never in the working
 * folder. The setup is read into a context of its own, with the temporary folder pointed at a test folder.
 */
class LogFolderDefaultTest {

    private static final String TEMPORARY_FOLDER = "java.io.tmpdir";

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-12")
    void withoutThePropertyTheFileGoesUnderTheTemporaryFolder(@TempDir Path temporary) throws JoranException {
        Optional<String> folder = Optional.ofNullable(System.getProperty(LogFolder.PROPERTY));
        String previousTemporary = System.getProperty(TEMPORARY_FOLDER);
        System.clearProperty(LogFolder.PROPERTY);
        System.setProperty(TEMPORARY_FOLDER, temporary.toString());
        LoggerContext context = new LoggerContext();
        try {
            Path file = configuredFile(context);

            assertThat(file).as("kalinka.log").isEqualTo(temporary.resolve("kalinka-logs").resolve("kalinka.log"));
            assertThat(Files.exists(Path.of("kalinka-logs"))).as("a log folder in the working folder").isFalse();
        } finally {
            context.stop();
            System.setProperty(TEMPORARY_FOLDER, previousTemporary);
            folder.ifPresent(value -> System.setProperty(LogFolder.PROPERTY, value));
        }
    }

    private static Path configuredFile(LoggerContext context) throws JoranException {
        JoranConfigurator configurator = new JoranConfigurator();
        configurator.setContext(context);
        configurator.doConfigure(LogFolderDefaultTest.class.getResource("/logback-spring.xml"));
        RollingFileAppender<ILoggingEvent> appender = (RollingFileAppender<ILoggingEvent>) context
                .getLogger(Logger.ROOT_LOGGER_NAME).getAppender("KALINKA_FILE");
        return Path.of(appender.getFile());
    }
}

package academy.server;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Keeps the lines one class logs, debug level and up, while it is open, so a test can read what a boundary wrote.
 * Closing it puts the logger back as it was.
 */
public final class LogLines implements AutoCloseable {

    private final Logger logger;
    private final Level previous;
    private final ListAppender<ILoggingEvent> kept = new ListAppender<>();

    private LogLines(Logger logger) {
        this.logger = logger;
        this.previous = logger.getLevel();
        kept.start();
        logger.addAppender(kept);
        logger.setLevel(Level.DEBUG);
    }

    /** Starts keeping the lines of the logger named for {@code source}. */
    public static LogLines of(Class<?> source) {
        return new LogLines((Logger) LoggerFactory.getLogger(source));
    }

    /** Every line kept so far, in order. */
    public List<ILoggingEvent> lines() {
        return List.copyOf(kept.list);
    }

    /** The lines at {@code level}, each as its formatted message. */
    public List<String> at(Level level) {
        return lines().stream().filter(line -> line.getLevel().equals(level)).map(ILoggingEvent::getFormattedMessage)
                .toList();
    }

    @Override
    public void close() {
        logger.detachAppender(kept);
        logger.setLevel(previous);
        kept.stop();
    }
}

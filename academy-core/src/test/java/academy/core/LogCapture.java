package academy.core;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Captures what academy-core sends to {@link System.Logger}, whose default backend is
 * java.util.logging. Close it to restore the logger.
 */
public final class LogCapture extends Handler implements AutoCloseable {

    private final Logger logger = Logger.getLogger(Warnings.LOGGER);
    private final Level previousLevel = logger.getLevel();
    private final List<LogRecord> records = new CopyOnWriteArrayList<>();

    public LogCapture() {
        setLevel(Level.ALL);
        logger.setLevel(Level.ALL);
        logger.addHandler(this);
    }

    /** Messages with their parameters filled in, as "LEVEL text". */
    public List<String> messages() {
        return records.stream()
                .map(logged -> logged.getLevel() + " " + java.text.MessageFormat.format(logged.getMessage(),
                        logged.getParameters() == null ? new Object[0] : logged.getParameters()))
                .toList();
    }

    @Override
    public void publish(LogRecord record) {
        records.add(record);
    }

    @Override
    public void flush() {
    }

    @Override
    public void close() {
        logger.removeHandler(this);
        logger.setLevel(previousLevel);
    }
}

package academy.core;

import java.util.function.Consumer;

/**
 * Default warning sink for academy-core: {@link System.Logger} at WARNING. Classes take a
 * {@code Consumer<String>} instead of a logging library, so tests can count warnings exactly.
 */
public final class Warnings {

    /** Logger name used by every academy-core class. */
    public static final String LOGGER = "academy.core";

    private Warnings() {
    }

    /** A sink that logs each message at WARNING to the {@code academy.core} system logger. */
    public static Consumer<String> systemLogger() {
        System.Logger logger = System.getLogger(LOGGER);
        return message -> logger.log(System.Logger.Level.WARNING, message);
    }
}

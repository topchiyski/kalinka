package academy.core.home;

import java.nio.file.Path;

/**
 * The resolved academy home and where it came from.
 *
 * @param path   absolute, normalized folder that holds {@code events.jsonl}
 * @param source which rule of technical design 6.1 matched
 */
public record AcademyHome(Path path, Source source) {

    /** The four sources of technical design 6.1, first match wins. */
    public enum Source {
        SYSTEM_PROPERTY,
        ENVIRONMENT,
        LOCAL_PROPERTIES,
        DEFAULT
    }

    /** True for {@code ~/.kalinka/profiles/default/}; anything else gets the DEV PROFILE banner. */
    public boolean isDefault() {
        return source == Source.DEFAULT;
    }
}

package academy.server.page;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * The operating system of this computer, as far as a page needs it: whether it is a Mac, whose Go to File keys differ.
 * The server runs on the learner's own computer, so its system is the learner's.
 */
@Component
class SystemName {

    private static final String MAC = "mac";

    private final boolean mac;

    SystemName(@Value("${os.name:}") String name) {
        this.mac = name.toLowerCase(Locale.ROOT).startsWith(MAC);
    }

    /** Whether this computer is a Mac. */
    boolean isMac() {
        return mac;
    }
}

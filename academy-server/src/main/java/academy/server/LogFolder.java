package academy.server;

import academy.core.home.AcademyHome;

import java.nio.file.Path;

/** Where the server's log file kalinka.log goes: the logs folder of the academy home, which the log setup reads. */
final class LogFolder {

    /** The system property the log setup reads for the folder of kalinka.log. */
    static final String PROPERTY = "academy.log.folder";

    private static final String NAME = "logs";

    private LogFolder() {
    }

    /** The logs folder of this academy home. */
    static Path in(AcademyHome home) {
        return home.path().resolve(NAME);
    }
}

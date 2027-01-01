package academy.server.diagnose;

import academy.core.AcademyException;

/** A file of the bundle could not be read, resolved or masked, so the command writes no bundle at all. */
final class BundleFailed extends AcademyException {

    private static final long serialVersionUID = 1L;

    BundleFailed(String message) {
        super(message);
    }

    BundleFailed(String message, Throwable cause) {
        super(message, cause);
    }
}

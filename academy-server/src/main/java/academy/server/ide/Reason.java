package academy.server.ide;

/** Why an open request answered {@code failed}, with the word the answer carries. */
enum Reason {

    NOT_A_COURSE("not-a-course"),
    OUTSIDE_COURSE("outside-course"),
    NO_SUCH_FILE("no-such-file"),
    NOT_ALLOWED_TYPE("not-allowed-type"),
    LINE_OUT_OF_RANGE("line-out-of-range"),
    NO_IDE_FOUND("no-ide-found"),
    BUSY("busy"),
    LAUNCH_ERROR("launch-error"),
    EXIT_CODE("exit-code");

    private final String word;

    Reason(String word) {
        this.word = word;
    }

    String word() {
        return word;
    }
}

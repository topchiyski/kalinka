package academy.core.event;

/** Argument checks shared by the event records. */
final class Checks { // four event records share this one check, and none of them owns it

    private Checks() {
    }

    /** Returns {@code value} when it is non-blank text; otherwise throws, naming the field. */
    static String text(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required and must not be blank");
        }
        return value;
    }
}

package academy.core.event;

/** {@code lesson.viewed}: the learner opened a lesson item in the browser. */
public record LessonViewed(Envelope envelope, String item) implements Event {

    public static final String TYPE = "lesson.viewed";

    public LessonViewed {
        if (envelope == null) {
            throw new IllegalArgumentException("envelope is required");
        }
        item = Checks.text(item, "item");
    }

    @Override
    public String type() {
        return TYPE;
    }
}

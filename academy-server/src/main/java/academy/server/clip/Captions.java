package academy.server.clip;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The captions of a clip: the text the browser shows over the video, and the same words as one paragraph for the learner
 * who reads instead.
 *
 * @param text  the captions file, as it is
 * @param words every caption's words, in order, in one line
 */
public record Captions(String text, String words) {

    private static final String FIRST_LINE = "WEBVTT";
    private static final Pattern BLANK_LINES = Pattern.compile("\\n{2,}");
    private static final Pattern TIMES = Pattern.compile("(?:\\d{2,}:)?[0-5]\\d:[0-5]\\d\\.\\d{3}[ \\t]+-->[ \\t]+"
            + "(?:\\d{2,}:)?[0-5]\\d:[0-5]\\d\\.\\d{3}");
    private static final Pattern MARKUP = Pattern.compile("[<&]");

    public Captions {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(words, "words");
    }

    /**
     * Reads a captions file: the fixed first line of its format, then captions with a blank line between two, each one
     * line of times and then its words.
     *
     * @throws IllegalArgumentException when the text is anything else, so a clip never plays with half its captions
     */
    static Captions read(String text) {
        String[] blocks = BLANK_LINES.split(text.replace("\r\n", "\n").strip());
        if (!blocks[0].equals(FIRST_LINE)) {
            throw new IllegalArgumentException("the captions do not start with the line " + FIRST_LINE
                    + " and a blank line");
        }
        List<String> captions = new ArrayList<>();
        for (int block = 1; block < blocks.length; block++) {
            captions.add(words(blocks[block], block));
        }
        if (captions.isEmpty()) {
            throw new IllegalArgumentException("the captions hold no caption");
        }
        return new Captions(text, String.join(" ", captions));
    }

    private static String words(String caption, int number) {
        String[] lines = caption.split("\n", 2);
        if (lines.length < 2 || !TIMES.matcher(lines[0]).matches()) {
            throw new IllegalArgumentException("caption " + number + " is not a line of times and then its words");
        }
        if (MARKUP.matcher(lines[1]).find()) {
            throw new IllegalArgumentException("caption " + number + " holds < or &, and a caption is plain words");
        }
        return lines[1].strip().replaceAll("\\s+", " ");
    }
}

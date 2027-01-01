package academy.core.redact;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Removes the user's home path from a failure message and limits its length. A later opt-in
 * export therefore never leaks a username (technical design 6.3, TEST-CONDITION-LOG-13 to TEST-CONDITION-LOG-15);
 * version 1 redacts only the home path: the username on its own, outside a path, stays in the message.
 * A Windows home is also redacted with its last folder in the short form Windows writes: the first
 * six letters and digits of the folder name, "~" and a number.
 */
public final class Redactor {

    /** Messages up to this many characters (UTF-16 units) stay whole. */
    public static final int MAX_LENGTH = 500;

    /** Appended to a truncated message. */
    public static final String TRUNCATION_MARKER = " [truncated]";

    // Windows writes a long folder name in its short form as its first six letters and digits, "~" and a number, and
    // a temporary folder path under the home often comes in that form; the Masker uses the same rule.
    private static final int SHORT_FORM_LETTERS = 6;

    // The forms of the home path, longest first; empty when there is nothing to redact.
    private final List<String> forms;

    // The forms of a Windows home with its last folder in the short form, up to and with the "~"; the number that
    // follows is matched apart. Empty for a home that is not a Windows one.
    private final List<String> shortForms;

    // True for a Windows home (drive letter): every character matches without regard to case.
    private final boolean ignoreCase;

    /** A redactor for {@code userHome}; a null, blank or file system root home redacts nothing. */
    public Redactor(String userHome) { // null is accepted: a JVM can lack user.home, and tests pin it
        String base = userHome == null ? "" : stripTrailingSeparators(userHome.strip());
        boolean root = base.length() < 2 || isDriveOnly(base);
        this.forms = root ? List.of() : forms(base);
        this.ignoreCase = isWindowsPath(base);
        this.shortForms = root || !ignoreCase ? List.of() : shortForms(base);
    }

    /** A redactor for this JVM's {@code user.home}. */
    public static Redactor forCurrentUser() {
        return new Redactor(System.getProperty("user.home"));
    }

    /** Redacts the home path, then truncates. Null stays null. */
    public String redact(String message) {
        if (message == null) {
            return null; // a bug's failure is nullable, and EventLog passes it through unchanged
        }
        // Redact first, so a home path that straddles the length limit never leaks half of itself.
        return truncate(redactHome(message));
    }

    /** Redacts the home path with no length limit, for the whole content of a file. */
    public String redactWithoutLimit(String text) {
        return redactHome(text);
    }

    private String redactHome(String message) {
        StringBuilder out = new StringBuilder(message.length());
        int position = 0;
        while (position < message.length()) {
            int matched = longestMatchLengthAt(message, position);
            if (matched > 0) {
                out.append('~');
                position += matched;
            } else {
                out.append(message.charAt(position));
                position++;
            }
        }
        return out.toString();
    }

    private int longestMatchLengthAt(String message, int at) {
        for (String form : forms) {
            if (matches(message, at, form)) {
                return form.length();
            }
        }
        return shortFormLengthAt(message, at);
    }

    // A short form counts only with one or more digits after its "~" and no letter right after them, so a longer
    // name that only starts like the short form stays.
    private int shortFormLengthAt(String message, int at) {
        for (String shortForm : shortForms) {
            if (matches(message, at, shortForm)) {
                int digitsStart = at + shortForm.length();
                int digitsEnd = digitsStart;
                while (digitsEnd < message.length() && isAsciiDigit(message.charAt(digitsEnd))) {
                    digitsEnd++;
                }
                boolean letterAfter = digitsEnd < message.length() && isAsciiLetter(message.charAt(digitsEnd));
                if (digitsEnd > digitsStart && !letterAfter) {
                    return digitsEnd - at;
                }
            }
        }
        return 0;
    }

    private boolean matches(String message, int at, String form) {
        if (at + form.length() > message.length()) {
            return false;
        }
        // Characters are compared directly, not with a CASE_INSENSITIVE | UNICODE_CASE Pattern: on JDK
        // 25.0.5 the C2 compiler made such patterns miss non-ASCII matches once hot (RedactionProperties).
        for (int offset = 0; offset < form.length(); offset++) {
            char actual = message.charAt(at + offset);
            char expected = form.charAt(offset);
            if (actual != expected
                    && !((ignoreCase || isHexDigitOfEscape(form, offset)) && sameLetter(actual, expected))) {
                return false;
            }
        }
        return true;
    }

    /** True for a hex digit that is one of the two characters after a % in a form. */
    static boolean isHexDigitOfEscape(String form, int offset) {
        return Character.digit(form.charAt(offset), 16) >= 0
                && ((offset >= 1 && form.charAt(offset - 1) == '%') || (offset >= 2 && form.charAt(offset - 2) == '%'));
    }

    /** The same letter in another case, by the rule String.equalsIgnoreCase uses. */
    static boolean sameLetter(char first, char second) {
        char upperFirst = Character.toUpperCase(first);
        char upperSecond = Character.toUpperCase(second);
        return upperFirst == upperSecond || Character.toLowerCase(upperFirst) == Character.toLowerCase(upperSecond);
    }

    private static String truncate(String message) {
        if (message.length() <= MAX_LENGTH) {
            return message;
        }
        int cut = Character.isHighSurrogate(message.charAt(MAX_LENGTH - 1)) ? MAX_LENGTH - 1 : MAX_LENGTH;
        return message.substring(0, cut) + TRUNCATION_MARKER;
    }

    /** {@code base} as given, with each slash kind swapped, and each of those percent-encoded; longest first. */
    static List<String> forms(String base) {
        Set<String> forms = new LinkedHashSet<>();
        for (String plain : List.of(base, base.replace('\\', '/'), base.replace('/', '\\'))) {
            forms.add(plain);
            forms.add(percentEncode(plain));
        }
        List<String> sorted = new ArrayList<>(forms);
        sorted.sort(Comparator.comparingInt(String::length).reversed());
        return List.copyOf(sorted);
    }

    /**
     * The forms of a Windows home with its last folder written as its first six ASCII letters and digits and "~";
     * empty when the folder name has no ASCII letter or digit to take.
     */
    static List<String> shortForms(String base) {
        int folderStart = Math.max(base.lastIndexOf('\\'), base.lastIndexOf('/')) + 1;
        String letters = base.substring(folderStart).replaceAll("[^A-Za-z0-9]", "");
        if (letters.isEmpty()) {
            return List.of();
        }
        return forms(base.substring(0, folderStart) + letters.substring(0, Math.min(SHORT_FORM_LETTERS,
                letters.length())) + "~");
    }

    static boolean isWindowsPath(String path) {
        return path.length() >= 3 && isAsciiLetter(path.charAt(0)) && path.charAt(1) == ':'
                && (path.charAt(2) == '\\' || path.charAt(2) == '/');
    }

    private static boolean isDriveOnly(String path) {
        return path.length() == 2 && isAsciiLetter(path.charAt(0)) && path.charAt(1) == ':';
    }

    private static boolean isAsciiLetter(char character) {
        return (character >= 'A' && character <= 'Z') || (character >= 'a' && character <= 'z');
    }

    private static boolean isAsciiDigit(char character) {
        return character >= '0' && character <= '9';
    }

    static String stripTrailingSeparators(String path) {
        int end = path.length();
        while (end > 0 && (path.charAt(end - 1) == '/' || path.charAt(end - 1) == '\\')) {
            end--;
        }
        return path.substring(0, end);
    }

    /**
     * Percent-encodes a space as {@code %20}, a backslash as {@code %5C}, a percent sign as
     * {@code %25} and non-ASCII as UTF-8 escapes in upper-case hex, and leaves the rest. So every
     * {@code %} in the encoded path starts a two-digit escape.
     */
    static String percentEncode(String path) {
        StringBuilder out = new StringBuilder();
        path.codePoints().forEach(cp -> {
            if (cp == ' ') {
                out.append("%20");
            } else if (cp == '\\') {
                out.append("%5C");
            } else if (cp == '%') {
                out.append("%25");
            } else if (cp < 0x80) {
                out.appendCodePoint(cp);
            } else {
                for (byte encoded : new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8)) {
                    out.append('%').append(String.format("%02X", encoded & 0xFF));
                }
            }
        });
        return out.toString();
    }
}

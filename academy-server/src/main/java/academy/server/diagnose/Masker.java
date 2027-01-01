package academy.server.diagnose;

import academy.core.redact.Redactor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masks what could name a person or open an account in a text: the user's home path becomes "~", and the user name
 * (also in its Windows short form), the machine name, the user and password in an address, the value of a pair named
 * like a password, token, secret or key, and a long run of base64 or hex characters each become "[masked]". An event
 * id, a UUID with hyphens, is never such a run, and neither is a file path, so both stay.
 */
final class Masker {

    /** What each masked part becomes. */
    static final String MASK = "[masked]";

    // An address with a user and a password before its host, such as a proxy setting: scheme://user:password@host.
    // A match starts only where a scheme can start, and no part gives back what it took, so a long line costs one
    // pass: without that, a megabyte of letters took hours (each start read to the end of the run and back).
    private static final Pattern ADDRESS_CREDENTIALS = Pattern.compile(
            "(?i)(?<![a-z0-9+.-])([a-z][a-z0-9+.-]*+://)[^/\\s:@]++:[^/\\s@]*+@");
    // A name, then = or :, maybe inside JSON quotes, then a value. It starts only where a name starts, for the same
    // reason as above; whether the name is a secret's is decided apart, by SECRET_NAME.
    private static final Pattern PAIR = Pattern.compile(
            "(?<![\\w.-])([\\w.-]++)(\"?\\s*+[=:]\\s*+\"?)([^\\s\"',;&}]++)");
    // A name holding password, passwd, pwd, token, secret or key names a secret.
    private static final Pattern SECRET_NAME = Pattern.compile("(?i)password|passwd|pwd|token|secret|key");
    // 40 or more base64 or hex characters with no hyphen; masked only when it holds both a digit and a letter.
    // "/" stays in the run: about half of all 40-character base64 tokens hold one.
    private static final Pattern LONG_RUN = Pattern.compile("[A-Za-z0-9+/_]{40,}={0,2}");
    // A run that reads as a file path stays: each part between slashes is a name, letters with maybe digits at its
    // end (lesson01). A random token almost never reads so: about one character in six of base64 is a digit, and
    // a digit before a letter in any one part, a "+" or a closing "=" makes it a token again.
    private static final Pattern PATH = Pattern.compile("/?[A-Za-z_]++[0-9]*+(?:/[A-Za-z_]++[0-9]*+)++/?");
    private static final int SHORTEST_NAME = 2;
    // Windows writes a long folder name in its short form as the first six letters and digits, "~" and a number,
    // and a temporary folder path often comes in that form, so the user's folder shows up under a second name.
    private static final int SHORT_FORM_LETTERS = 6;

    private final Redactor redactor;
    private final Redactor escapedRedactor;
    private final List<String> names;
    private final List<Pattern> shortForms;

    // A JSON line, such as one of the event log, writes each backslash of a Windows path twice, so that form of the
    // home path gets a redactor of its own.
    Masker(String userHome, List<String> names) {
        this.redactor = new Redactor(userHome);
        this.escapedRedactor = new Redactor(userHome == null ? null : userHome.replace("\\", "\\\\"));
        this.names = names.stream()
                .map(String::strip)
                .filter(name -> name.length() >= SHORTEST_NAME)
                .sorted(Comparator.comparingInt(String::length).reversed())
                .toList();
        this.shortForms = this.names.stream()
                .map(name -> name.replaceAll("[^A-Za-z0-9]", ""))
                .filter(letters -> letters.length() >= SHORTEST_NAME)
                .map(letters -> letters.substring(0, Math.min(SHORT_FORM_LETTERS, letters.length())))
                .distinct()
                .map(Masker::shortFormOf)
                .toList();
    }

    /** The masker for this computer: its user's home and user name, and its machine name from the environment. */
    static Masker forThisComputer() {
        List<String> names = new ArrayList<>();
        names.add(System.getProperty("user.name", ""));
        names.add(Objects.requireNonNullElse(System.getenv("COMPUTERNAME"), ""));
        names.add(Objects.requireNonNullElse(System.getenv("HOSTNAME"), ""));
        return new Masker(System.getProperty("user.home"), names);
    }

    /** The text with the home path, the names, the address credentials, the secret values and the long runs masked. */
    String mask(String text) {
        String withoutHome = redactor.redactWithoutLimit(escapedRedactor.redactWithoutLimit(text));
        String withoutNames = maskNames(withoutHome);
        String withoutCredentials = ADDRESS_CREDENTIALS.matcher(withoutNames)
                .replaceAll(address -> Matcher.quoteReplacement(address.group(1) + MASK + "@"));
        String withoutPairs = maskSecretPairs(withoutCredentials);
        return LONG_RUN.matcher(withoutPairs).replaceAll(run -> Matcher.quoteReplacement(maskedRun(run.group())));
    }

    // After a pair whose name is not a secret's, the search goes on from its value, which can hold a pair of its own
    // (user=password=hunter2).
    private static String maskSecretPairs(String text) {
        StringBuilder masked = new StringBuilder(text.length());
        Matcher pair = PAIR.matcher(text);
        int copied = 0;
        int from = 0;
        while (pair.find(from)) {
            if (SECRET_NAME.matcher(pair.group(1)).find()) {
                masked.append(text, copied, pair.start(3)).append(MASK);
                copied = pair.end();
                from = pair.end();
            } else {
                from = pair.end(2);
            }
        }
        return masked.append(text, copied, text.length()).toString();
    }

    private String maskNames(String text) {
        String masked = text;
        for (String name : names) {
            masked = maskWord(masked, name);
        }
        for (Pattern shortForm : shortForms) {
            masked = shortForm.matcher(masked).replaceAll(MASK);
        }
        return masked;
    }

    // ASCII letters and digits only, so a case-insensitive Pattern is safe here.
    private static Pattern shortFormOf(String letters) {
        return Pattern.compile("(?<![A-Za-z0-9])" + Pattern.quote(letters) + "~[0-9]+(?![A-Za-z0-9])",
                Pattern.CASE_INSENSITIVE);
    }

    // Compared character by character, as the Redactor does: a case-insensitive Unicode Pattern missed non-ASCII
    // matches on JDK 25.0.5 once hot.
    private static String maskWord(String text, String word) {
        StringBuilder masked = new StringBuilder(text.length());
        int position = 0;
        while (position < text.length()) {
            if (text.regionMatches(true, position, word, 0, word.length()) && isEdge(text, position - 1)
                    && isEdge(text, position + word.length())) {
                masked.append(MASK);
                position += word.length();
            } else {
                masked.append(text.charAt(position));
                position++;
            }
        }
        return masked.toString();
    }

    private static boolean isEdge(String text, int index) {
        return index < 0 || index >= text.length() || !Character.isLetterOrDigit(text.charAt(index));
    }

    private static String maskedRun(String run) {
        boolean digit = run.chars().anyMatch(Character::isDigit);
        boolean letter = run.chars().anyMatch(Character::isLetter);
        return digit && letter && !PATH.matcher(run).matches() ? MASK : run;
    }
}

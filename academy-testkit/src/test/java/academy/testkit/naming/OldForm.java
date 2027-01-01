package academy.testkit.naming;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A short form that was renamed to whole words. A word form matches a whole lowercase word; a text
 * form is found anywhere in a line.
 */
record OldForm(OldFormScope scope, Pattern form, String writeInstead) {

    /** True when the word is this form and the form counts anywhere. */
    boolean isWord(String lowercaseWord) {
        return scope == OldFormScope.WORD && form.matcher(lowercaseWord).matches();
    }

    /** True when the word is this form and the form counts in a file, folder or Java name. */
    boolean isNameWord(String lowercaseWord) {
        return scope != OldFormScope.TEXT && form.matcher(lowercaseWord).matches();
    }

    /** The first text in the line that this text form matches; empty for a word form. */
    Optional<String> foundIn(String line) {
        if (scope != OldFormScope.TEXT) {
            return Optional.empty();
        }
        Matcher match = form.matcher(line);
        return match.find() ? Optional.of(match.group()) : Optional.empty();
    }
}

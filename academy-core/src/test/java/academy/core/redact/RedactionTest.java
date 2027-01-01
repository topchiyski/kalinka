package academy.core.redact;

import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** "Redaction" of docs/testing/test-design/event-log-and-home.md, TEST-CONDITION-LOG-13 and TEST-CONDITION-LOG-14. */
class RedactionTest {

    static final String MARKER = " [truncated]";

    final Redactor redactor = new Redactor("/home/nobody");

    static String text(int length) {
        StringBuilder sb = new StringBuilder();
        for (int position = 0; position < length; position++) {
            sb.append((char) ('a' + position % 26));
        }
        return sb.toString();
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-13")
    void messagesOf499And500CharactersAreKeptWhole() {
        assertThat(redactor.redact(text(499))).isEqualTo(text(499));
        assertThat(redactor.redact(text(500))).isEqualTo(text(500));
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-13")
    void aMessageOf501CharactersIsTruncatedTo500WithAMarker() {
        String result = redactor.redact(text(501));

        assertThat(result).isEqualTo(text(500) + MARKER);
        assertThat(Redactor.TRUNCATION_MARKER).isEqualTo(MARKER);
        assertThat(Redactor.MAX_LENGTH).isEqualTo(500);
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-13")
    void truncationNeverSplitsASurrogatePair() {
        String emoji = "\uD83D\uDE00";
        String message = text(499) + emoji + "tail";

        String result = redactor.redact(message);

        assertThat(result).isEqualTo(text(499) + MARKER);
        assertThat(redactor.redact(text(498) + emoji + "tail")).isEqualTo(text(498) + emoji + MARKER);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-10")
    void aWholeFileIsRedactedWithNoLengthLimit() {
        String file = text(600) + " /home/nobody/notes.txt " + text(600);

        String redacted = redactor.redactWithoutLimit(file);

        assertThat(redacted).as("a text of 1,200 characters with the home in the middle")
                .isEqualTo(text(600) + " ~/notes.txt " + text(600));
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void unixHomeIsReplacedInPlainAndPercentEncodedForm() {
        Redactor unix = new Redactor("/home/anna smith/");

        assertThat(unix.redact("at /home/anna smith/Test.java and file:///home/anna%20smith/x and /home/anna%20Smith"))
                .isEqualTo("at ~/Test.java and file://~/x and /home/anna%20Smith");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void windowsHomeIsReplacedInWindowsUnixDriveCaseAndPercentEncodedForms() {
        Redactor windows = new Redactor("C:\\Users\\Анна Smith");

        String message = String.join(" | ",
                "C:\\Users\\Анна Smith\\Test.java",
                "C:/Users/Анна Smith/Test.java",
                "c:\\users\\анна smith\\x",
                "C:%5CUsers%5C%D0%90%D0%BD%D0%BD%D0%B0%20Smith%5Cy",
                "file:///C:/Users/%d0%90%d0%bd%d0%bd%d0%b0%20Smith/z");

        assertThat(windows.redact(message)).isEqualTo("~\\Test.java | ~/Test.java | ~\\x | ~%5Cy | file:///~/z");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void theShortFormOfAWindowsHomeInATemporaryFolderIsRedacted() {
        Redactor windows = new Redactor("C:\\Users\\developer");

        String message = String.join(" | ",
                "C:\\Users\\DEVELO~1\\AppData\\Local\\Temp\\junit-1\\academy-home",
                "C:/Users/DEVELO~1/AppData/Local/Temp",
                "c:\\users\\develo~12\\x",
                "C:%5CUsers%5CDEVELO~1%5Cy",
                "at C:\\Users\\DEVELO~1");

        assertThat(windows.redact(message)).as("backslashes, slashes, lower case, two digits, percent-encoded, at the end")
                .isEqualTo("~\\AppData\\Local\\Temp\\junit-1\\academy-home | ~/AppData/Local/Temp | ~\\x | ~%5Cy | at ~");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void aHomeWithASpaceAndSixOrFewerLettersHasAShortForm() {
        Redactor windows = new Redactor("C:\\Users\\Jo Ann");

        assertThat(windows.redact("C:\\Users\\JOANN~1\\x and C:\\Users\\Jo Ann\\y"))
                .as("the short form JOANN~1 and the long form").isEqualTo("~\\x and ~\\y");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void theNumberOfAShortFormMayHoldEveryDigit() {
        Redactor windows = new Redactor("C:\\Users\\developer");

        assertThat(windows.redact("C:\\Users\\DEVELO~9\\x and C:\\Users\\DEVELO~10\\y"))
                .as("a short form whose number ends in 9, and one whose number holds 0").isEqualTo("~\\x and ~\\y");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void anotherUsersShortFormStays() {
        Redactor windows = new Redactor("C:\\Users\\developer");

        assertThat(windows.redact("C:\\Users\\OTHERU~1\\x")).as("the short form of another user's folder")
                .isEqualTo("C:\\Users\\OTHERU~1\\x");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void aShortFormWithALetterRightAfterItsNumberStays() {
        Redactor windows = new Redactor("C:\\Users\\developer");

        assertThat(windows.redact("C:\\Users\\DEVELO~1x")).as("a longer name that only starts like the short form")
                .isEqualTo("C:\\Users\\DEVELO~1x");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void aShortFormWithNoNumberStays() {
        Redactor windows = new Redactor("C:\\Users\\developer");

        assertThat(windows.redact("C:\\Users\\DEVELO~\\x")).as("a \"~\" with no number after it")
                .isEqualTo("C:\\Users\\DEVELO~\\x");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void aShortFormUnderAnotherDriveStays() {
        Redactor windows = new Redactor("C:\\Users\\developer");

        assertThat(windows.redact("D:\\Users\\DEVELO~1\\x")).as("the same folder name on another drive")
                .isEqualTo("D:\\Users\\DEVELO~1\\x");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void aShortFormOutsideAPathStays() {
        Redactor windows = new Redactor("C:\\Users\\developer");

        assertThat(windows.redact("DEVELO~1 on its own")).as("a short form with no home path before it")
                .isEqualTo("DEVELO~1 on its own");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void aUnixHomeHasNoShortForm() {
        assertThat(new Redactor("/home/developer").redact("/home/DEVELO~1/x")).as("Unix writes no short form")
                .isEqualTo("/home/DEVELO~1/x");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void aLastFolderWithNoAsciiLetterOrDigitHasNoShortForm() {
        Redactor windows = new Redactor("C:\\Users\\Анна");

        assertThat(windows.redact("C:\\Users\\~1\\x and C:\\Users\\Анна\\y"))
                .as("nothing to take for a short form; the long form still goes").isEqualTo("C:\\Users\\~1\\x and ~\\y");
    }

    @Test
    void theShrunkCounterexampleFromP06IsRedacted() {
        // RedactionProperties found this one when a case-insensitive regex was used (JDK 25.0.5 C2).
        Redactor windows = new Redactor("A:\\Users\\aEaaaaa\u0410");

        assertThat(windows.redact("a:\\uSERS\\AeAAAAA\u0430\\1.2")).isEqualTo("~\\1.2");
    }

    @Test
    void hexCaseIsIgnoredOnlyInsideEscapes() {
        assertThat(Redactor.isHexDigitOfEscape("a%2Fb", 2)).isTrue();
        assertThat(Redactor.isHexDigitOfEscape("a%2Fb", 3)).isTrue();
        assertThat(Redactor.isHexDigitOfEscape("a%2Fb", 4)).isFalse();
        assertThat(Redactor.isHexDigitOfEscape("a%2Fb", 1)).isFalse();
        assertThat(Redactor.isHexDigitOfEscape("50% off", 4)).isFalse();
        assertThat(Redactor.isHexDigitOfEscape("%0C", 1)).isTrue();
        assertThat(Redactor.isHexDigitOfEscape("%0C", 2)).isTrue();
        assertThat(Redactor.isHexDigitOfEscape("%0C", 0)).isFalse();
        assertThat(new Redactor("\\\\server\\Анна").redact("%5c%5cserver%5c%d0%90%d0%bd%d0%bd%d0%b0/x")).isEqualTo("~/x");
        assertThat(new Redactor("/home/ab").redact("/home/AB/x /home/ab/y")).isEqualTo("/home/AB/x ~/y");
    }

    @Test
    void formsAreLongestFirstAndIncludeEveryEncoding() {
        assertThat(Redactor.forms("C:\\a b")).containsExactly("C:%5Ca%20b", "C:/a%20b", "C:\\a b", "C:/a b");
        assertThat(Redactor.isWindowsPath("C:/x")).isTrue();
        assertThat(Redactor.isWindowsPath("/C:/x")).isFalse();
        assertThat(Redactor.isWindowsPath("1:/x")).isFalse();
        assertThat(Redactor.isWindowsPath("C:x")).isFalse();
        assertThat(Redactor.isWindowsPath("C:/")).isTrue();
        assertThat(Redactor.isWindowsPath("C:")).isFalse();
        for (String drive : new String[]{"A", "Z", "a", "z"}) {
            assertThat(Redactor.isWindowsPath(drive + ":\\x")).as(drive).isTrue();
        }
        for (String notADrive : new String[]{"@", "[", "`", "{"}) {
            assertThat(Redactor.isWindowsPath(notADrive + ":\\x")).as(notADrive).isFalse();
        }
        assertThat(new Redactor("z:\\Users\\Bob").redact("Z:\\USERS\\bob\\1")).isEqualTo("~\\1");
        assertThat(new Redactor("z:").redact("z:\\x")).isEqualTo("z:\\x");
    }

    @Test
    void sameLetterFollowsEqualsIgnoreCase() {
        assertThat(Redactor.sameLetter('a', 'A')).isTrue();
        assertThat(Redactor.sameLetter('\u0410', '\u0430')).isTrue();
        assertThat(Redactor.sameLetter('a', 'b')).isFalse();
        assertThat(Redactor.sameLetter('\u0130', 'i')).isEqualTo("\u0130".equalsIgnoreCase("i"));
    }

    @Test
    void aMatchAtTheVeryEndOfTheMessageIsRedacted() {
        assertThat(new Redactor("/home/ab").redact("x /home/ab")).isEqualTo("x ~");
        assertThat(new Redactor("/home/ab").redact("x /home/a")).isEqualTo("x /home/a");
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-14")
    void everyOccurrenceIsReplaced() {
        Redactor unix = new Redactor("/Users/bob");

        assertThat(unix.redact("/Users/bob/a /Users/bob/b \\Users\\bob\\c")).isEqualTo("~/a ~/b ~\\c");
    }

    @Test
    void redactionRunsBeforeTruncationSoAStraddlingHomeNeverLeaks() {
        String home = "/home/someone-with-a-long-name";
        String message = text(480) + home + "/Test.java";

        String result = new Redactor(home).redact(message);

        assertThat(message).hasSizeGreaterThan(Redactor.MAX_LENGTH);
        assertThat(result).isEqualTo(text(480) + "~/Test.java");
        assertThat(result).doesNotContain("/home/some");
    }

    @Test
    void unixHomesAreCaseSensitive() {
        assertThat(new Redactor("/home/anna").redact("/HOME/ANNA/x")).isEqualTo("/HOME/ANNA/x");
    }

    @Test
    void nullBlankAndRootHomesRedactNothing() {
        for (String home : new String[]{null, "", "  ", "/", "C:\\", "C:", "\\\\"}) {
            assertThat(new Redactor(home).redact("C:\\x /y")).as("home %s", home).isEqualTo("C:\\x /y");
        }
        assertThat(new Redactor("/h").redact("a/h/b")).isEqualTo("a~/b");
    }

    @Test
    void nullStaysNull() {
        assertThat(redactor.redact(null)).isNull();
    }

    @Test
    void forCurrentUserRedactsUserHome() {
        String home = System.getProperty("user.home");

        assertThat(Redactor.forCurrentUser().redact("in " + home + "/x")).isEqualTo("in ~/x");
    }

    @Test
    void percentEncodingCoversSpaceBackslashPercentAndNonAscii() {
        assertThat(Redactor.percentEncode("C:\\A b\u00e9")).isEqualTo("C:%5CA%20b%C3%A9");
        assertThat(Redactor.percentEncode("/plain~\u007f")).isEqualTo("/plain~\u007f");
        assertThat(Redactor.percentEncode("\u0080")).isEqualTo("%C2%80");
        assertThat(Redactor.percentEncode("50%")).isEqualTo("50%25");
        assertThat(Redactor.stripTrailingSeparators("/a/b//\\")).isEqualTo("/a/b");
    }

    @Test
    void aUnixHomeWithNonAsciiMatchesPercentEscapesInEitherHexCaseButKeepsItsLetterCase() {
        Redactor unix = new Redactor("/home/Анна");

        assertThat(unix.redact("a /home/%d0%90%d0%bd%d0%bd%d0%b0/x b /home/%D0%90%D0%BD%D0%BD%D0%B0/y"))
                .isEqualTo("a ~/x b ~/y");
        assertThat(unix.redact("/home/анна/z")).isEqualTo("/home/анна/z");
    }

    @Test
    void lettersThatLookLikeHexStayLiteralInTheEncodedForm() {
        Redactor unix = new Redactor("/home/dead beef");

        assertThat(unix.redact("at /home/dead%20beef/x")).isEqualTo("at ~/x");
    }

    @Test
    void aLiteralPercentSignInTheHomeIsRedactedInBothForms() {
        Redactor unix = new Redactor("/home/50% off");

        assertThat(unix.redact("/home/50% off/a and /home/50%25%20off/b")).isEqualTo("~/a and ~/b");
    }

    @Test
    void longerFormsWinOverShorterOnes() {
        Redactor windows = new Redactor("C:\\Users\\a b");

        assertThat(windows.redact("C:%5CUsers%5Ca%20b and C:/Users/a b")).isEqualTo("~ and ~");
    }
}

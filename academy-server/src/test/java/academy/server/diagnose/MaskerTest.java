package academy.server.diagnose;

import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What the masker hides in a log line or a file, and what it must keep for the line to stay useful. */
class MaskerTest {

    final Masker masker = new Masker("/home/ana", List.of("ana", "LAPTOP-7", " ", "x"));

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void anEventIdSurvives() {
        String line = "event.ingested type=test.finished id=0193f2c1-7b3a-7c2e-9d41-5a6b7c8d9e0f status=PASSED";

        assertThat(masker.mask(line)).isEqualTo(line);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void theHomePathBecomesATilde() {
        assertThat(masker.mask("reading event log /home/ana/.kalinka/events.jsonl"))
                .isEqualTo("reading event log ~/.kalinka/events.jsonl");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void theUserNameAndTheMachineNameAreMaskedAsWholeWordsInAnyCase() {
        assertThat(masker.mask("Ana on laptop-7 ate a banana"))
                .isEqualTo("[masked] on [masked] ate a banana");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void theWindowsShortFormOfALongUserNameIsMasked() {
        Masker longName = new Masker("D:\\home\\anastasia", List.of("anastasia"));

        assertThat(longName.mask("academy home C:\\Users\\ANASTA~1\\AppData\\Local\\Temp\\junit-1"))
                .isEqualTo("academy home C:\\Users\\[masked]\\AppData\\Local\\Temp\\junit-1");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void aWindowsHomePathWrittenInAJsonLineBecomesATilde() {
        Masker windows = new Masker("C:\\Users\\zed", List.of());

        assertThat(windows.mask("{\"message\":\"no file C:\\\\Users\\\\zed\\\\.kalinka\\\\x.txt\"}"))
                .isEqualTo("{\"message\":\"no file ~\\\\.kalinka\\\\x.txt\"}");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void theMaskerOfThisComputerMasksItsUserName() {
        String user = System.getProperty("user.name");

        assertThat(Masker.forThisComputer().mask("run by " + user)).isEqualTo("run by " + Masker.MASK);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void aBlankOrOneLetterNameMasksNothing() {
        assertThat(masker.mask("x marks the spot")).isEqualTo("x marks the spot");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void aTwoLetterNameIsMasked() {
        Masker twoLetters = new Masker("/home/jo", List.of("Jo"));

        assertThat(twoLetters.mask("Jo wrote this")).as("a name of exactly two letters is long enough to mask")
                .isEqualTo("[masked] wrote this");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void aNameWithTwoLettersOrDigitsHasAShortForm() {
        Masker twoLetters = new Masker("/home/jo", List.of("J.O"));

        assertThat(twoLetters.mask("temp C:\\Users\\JO~1\\Temp")).as("the short form JO~1 of the name J.O")
                .isEqualTo("temp C:\\Users\\[masked]\\Temp");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void aNameWithOneLetterOrDigitHasNoShortForm() {
        Masker oneLetter = new Masker("/home/x", List.of("x."));

        assertThat(oneLetter.mask("temp C:\\Users\\X~1\\Temp")).as("one letter is too short for a short form")
                .isEqualTo("temp C:\\Users\\X~1\\Temp");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void aNameRightAfterALetterAtTheStartIsNotAWord() {
        assertThat(masker.mask("bana")).as("the name ana inside the word bana is not a word of its own")
                .isEqualTo("bana");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void theValueOfAPairNamedLikeASecretIsMasked() {
        assertThat(masker.mask("password=hunter2 db.token: abc-123 \"apiKey\": \"k-77\" name=shelf"))
                .isEqualTo("password=[masked] db.token: [masked] \"apiKey\": \"[masked]\" name=shelf");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void aSecretPairInTheValueOfAnotherPairIsMasked() {
        assertThat(masker.mask("user=password=hunter2 url=x?token=abc"))
                .isEqualTo("user=password=[masked] url=x?token=[masked]");
    }

    @Test
    @Timeout(5)
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void aMegabyteLineWithNoSpaceIsMaskedInOnePass() {
        String run = "o".repeat(1024 * 1024);
        String address = "s".repeat(1024 * 1024) + "://" + "u".repeat(1024 * 1024);

        assertThat(masker.mask(run)).as("a run of letters").isEqualTo(run);
        assertThat(masker.mask(address)).as("a scheme with no user and password").isEqualTo(address);
    }

    @Test
    @TestCase("SECURITY-23")
    void theUserAndPasswordOfAnAddressAreMaskedAndTheRestStays() {
        String line = "proxy HTTPS_PROXY=http://proxyuser:pa55word@proxy.example:3128/ and https://shelf/books";

        assertThat(masker.mask(line))
                .isEqualTo("proxy HTTPS_PROXY=http://[masked]@proxy.example:3128/ and https://shelf/books");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void aLongRunOfLettersAndDigitsIsMaskedAndALongWordIsNot() {
        String token = "ghp" + "A1b2C3d4E5f6G7h8I9j0K1l2M3n4O5p6Q7r8S9t0";
        String word = "a".repeat(45);

        assertThat(masker.mask("sent " + token + " and " + word)).isEqualTo("sent [masked] and " + word);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void aLongFilePathStays() {
        String path = "exercises/api-rest-assured/lesson01/FirstRequestExerciseTest.java";

        assertThat(masker.mask(path)).isEqualTo(path);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void aLongBase64TokenWithASlashIsMasked() {
        String withSlashAndPlus = "q8Zr/W3x+Yp1Lk7Vt2Nb0Mc4Hd9Jf6Gs5Ae3Ri8Uo1=";
        String withSlashOnly = "dGhpcyBpcyBh/c2VjcmV0IHRva2VuIHdpdGggYSBzbGFzaA";

        assertThat(masker.mask("token " + withSlashAndPlus)).as("a slash, a plus and a closing =")
                .isEqualTo("token [masked]");
        assertThat(masker.mask("token " + withSlashOnly)).as("a slash only").isEqualTo("token [masked]");
    }
}

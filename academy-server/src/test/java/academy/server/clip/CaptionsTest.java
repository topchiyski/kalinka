package academy.server.clip;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Reading a clip's captions: the words a learner can read instead, and every text that is not captions refused. */
class CaptionsTest {

    private static final String CAPTIONS = """
            WEBVTT

            00:00.000 --> 00:02.500
            A test is a question
            you ask a system.

            00:00:02.500 --> 00:00:05.000
            A good question has a wrong answer.
            """;

    /** The words are every caption's words in one line, without the times. */
    @Test
    void theWordsAreEveryCaptionInOrder() {
        assertThat(Captions.read(CAPTIONS).words()).as("the two captions, the first one written on two lines")
                .isEqualTo("A test is a question you ask a system. A good question has a wrong answer.");
    }

    /** The browser gets the file as it is. */
    @Test
    void theTextIsTheFileAsItIs() {
        assertThat(Captions.read(CAPTIONS).text()).as("the captions file").isEqualTo(CAPTIONS);
    }

    /** A file checked out on Windows ends its lines in two characters and reads the same. */
    @Test
    void windowsLineEndsReadTheSame() {
        assertThat(Captions.read(CAPTIONS.replace("\n", "\r\n")).words()).as("the words with Windows line ends")
                .isEqualTo(Captions.read(CAPTIONS).words());
    }

    /** A text that is not captions is refused with a reason. */
    @ParameterizedTest
    @ValueSource(strings = {
        "",
        "WEBVTT",
        "00:00.000 --> 00:02.500\nNo first line.",
        "WEBVTT\n\nWords with no line of times.",
        "WEBVTT\n\n00:00.000 --> 00:02.500",
        "WEBVTT\n\n00:02 --> 00:03\nTimes without thousandths.",
        "WEBVTT\n\n00:00.000 --> 00:02.500\nWords in <b>markup</b>."
    })
    void aTextThatIsNotCaptionsIsRefused(String text) {
        assertThatThrownBy(() -> Captions.read(text)).as("the captions text \"%s\"", text)
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("caption");
    }
}

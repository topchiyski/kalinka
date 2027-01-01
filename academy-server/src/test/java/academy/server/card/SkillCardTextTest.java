package academy.server.card;

import academy.server.PhraseLists;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static academy.server.card.FixtureLearners.COURSE;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The card a learner may share claims practice and nothing more, and puts no pressure on anyone
 * (TEST-CONDITION-API-21).
 */
class SkillCardTextTest {

    @TestCase("TEST-CONDITION-API-21")
    @Test
    void learnerAsCardHoldsNoClaimWordAndNoListedPhrase() {
        String text = SkillCard.from(COURSE, FixtureLearners.learnerA().evidence(), Optional.empty()).text();

        assertThat(PhraseLists.foundIn(text)).as("banned words and phrases in\n" + text).isEmpty();
    }

    @TestCase("TEST-CONDITION-API-21")
    @Test
    void learnerBsCardOnADevProfileHoldsNoClaimWordAndNoListedPhrase() {
        String text = SkillCard.from(COURSE, FixtureLearners.learnerB().evidence(), Optional.of("D:\\kalinka-dev"))
                .text();

        assertThat(PhraseLists.foundIn(text)).as("banned words and phrases in\n" + text).isEmpty();
    }

    @TestCase("TEST-CONDITION-API-21")
    @Test
    void theCheckFindsAClaimWordInAnyCase() {
        assertThat(PhraseLists.foundIn("Caught 4 of 4. Verified by Kalinka.")).containsExactly("verified");
    }
}

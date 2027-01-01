package academy.server.progress;

import academy.core.log.UndoRefusal;
import academy.server.PhraseLists;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every message of the reset, undo and plan endpoints states a fact and puts no pressure on anyone
 * (TEST-CONDITION-API-21).
 */
class ProgressMessagesTextTest {

    @TestCase("TEST-CONDITION-API-21")
    @Test
    void noResetUndoOrPlanMessageHoldsAClaimWordOrAListedPhrase() {
        for (String message : everyMessage()) {
            assertThat(PhraseLists.foundIn(message)).as("banned words and phrases in: " + message).isEmpty();
        }
    }

    private static List<String> everyMessage() {
        List<String> messages = new ArrayList<>(List.of(ProgressMessages.RESET_REFUSED, ProgressMessages.NO_RESET,
                ProgressMessages.PLAN_FIELDS, ProgressMessages.PLAN_NOT_SAVED, ProgressMessages.notADay("SOMEDAY"),
                ProgressMessages.listedTwice(DayOfWeek.MONDAY), ProgressMessages.notATime("25:00"),
                ProgressMessages.notAZone("Mars/Base")));
        for (UndoRefusal refusal : UndoRefusal.values()) {
            messages.add(ProgressMessages.undoRefused(refusal, Optional.of("events-2026-12-06T10-00-00.000Z.jsonl")));
            messages.add(ProgressMessages.undoRefused(refusal, Optional.empty()));
        }
        return messages;
    }
}

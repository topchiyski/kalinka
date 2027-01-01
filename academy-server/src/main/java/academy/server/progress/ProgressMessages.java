package academy.server.progress;

import academy.core.log.UndoRefusal;

import java.time.DayOfWeek;
import java.util.Optional;

/**
 * Every message the reset, undo and plan endpoints show the learner. Each states what happened and what to do; none
 * frames a loss or a deadline, and the archive is named by its file name only.
 */
public final class ProgressMessages {

    public static final String NOTHING_CHANGED = "Nothing was changed.";
    public static final String RESET_REFUSED = "Kalinka could not archive the event log, because another program may "
            + "have it open. Close it and try again. " + NOTHING_CHANGED;
    public static final String NO_RESET = "There is no reset to undo. " + NOTHING_CHANGED;
    public static final String PLAN_FIELDS = "The plan needs \"days\" (a list, possibly empty) and \"zone\".";
    public static final String PLAN_NOT_SAVED = "Kalinka could not save the plan. Nothing was changed; try again.";

    private ProgressMessages() {
    }

    /** The message for an undo that did not happen. */
    public static String undoRefused(UndoRefusal refusal, Optional<String> archive) {
        String name = archive.orElse("");
        return switch (refusal) {
            case NO_RESET -> NO_RESET;
            case NEW_RESULTS -> "Undo works only right after a reset, before any new result. Your earlier results are "
                    + "kept in the archive file " + name + ". " + NOTHING_CHANGED;
            case ARCHIVE_MISSING -> "The archive file " + name + " is not in the academy home, so there is nothing "
                    + "to restore. " + NOTHING_CHANGED;
            case NEW_RESULT_DURING_UNDO -> "A new result arrived during the undo. Your earlier results are kept in the "
                    + "archive file " + name + ". " + NOTHING_CHANGED;
            case LOCKED, REFUSED_BY_FILE_SYSTEM -> archive.isPresent()
                    ? "Kalinka could not restore the archive file " + name + ", because another program may have the "
                            + "event log open. Close it and try again. " + NOTHING_CHANGED
                    : "Kalinka could not undo the reset, because another program may have the event log open. Close "
                            + "it and try again. " + NOTHING_CHANGED;
        };
    }

    static String notADay(String value) {
        return "\"" + value + "\" is not a day name. Use MONDAY to SUNDAY.";
    }

    static String listedTwice(DayOfWeek day) {
        return day + " is listed twice. List each day once.";
    }

    static String notATime(String value) {
        return "\"" + value + "\" is not a time. Use HH:mm, for example 08:30.";
    }

    static String notAZone(String value) {
        return "\"" + value + "\" is not a time zone Kalinka knows. Use a name such as Europe/Sofia.";
    }
}

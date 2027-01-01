package academy.server.page;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The Results page (TEST-CONDITION-CONTRACT-13 to TEST-CONDITION-CONTRACT-15): the last run of each item the learner
 * has run, in lesson and item order, exactly as the progress answer holds it. It holds no word of its own; the page
 * reads every word by the keys it holds.
 *
 * @param runs the last run of each item, or none before the first run
 */
record ResultsModel(List<LastRun> runs) {

    ResultsModel {
        runs = List.copyOf(runs);
    }

    /** Whether nothing has run yet, so the page says where a result comes from. */
    public boolean nothingYet() {
        return runs.isEmpty();
    }

    /**
     * The last run of one item. An exercise is named by its lesson and its number, as on Lessons; any other item, such
     * as a red test, by its ID, since it has no number of its own.
     *
     * @param item     the item's ID
     * @param lesson   the lesson that holds the item, or none when no lesson of the clone does
     * @param number   the exercise's place among its lesson's exercises, from 1, or none for an item that is not one
     * @param attempts the runs of the item since the last reset
     * @param status   the last run's status, as the test's JVM reported it
     * @param state    whether the last run was graded
     * @param bugs     the last run's planted bugs, none when it was not graded or errored
     */
    record LastRun(String item, Optional<LessonLink> lesson, Optional<Integer> number, long attempts, String status,
                   RunState state, List<BugEntry> bugs) {

        LastRun {
            Objects.requireNonNull(item, "item");
            Objects.requireNonNull(lesson, "lesson");
            Objects.requireNonNull(number, "number");
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(state, "state");
            bugs = List.copyOf(bugs);
        }

        /** The lesson as a list of one, or an empty list, so the page shows it by iterating. */
        public List<LessonLink> lessonShown() {
            return lesson.stream().toList();
        }

        /** The exercise's number as a list of one, or an empty list for an item that is not an exercise. */
        public List<Integer> numberShown() {
            return number.stream().toList();
        }

        /** The item's ID as a list of one when the item has no number, or an empty list. */
        public List<String> itemShown() {
            return number.isPresent() ? List.of() : List.of(item);
        }

        /** Whether the page says how many planted bugs the run caught. */
        public boolean counted() {
            return !bugs.isEmpty();
        }

        /** The planted bugs the run caught; only the caught verdict counts. */
        public long caught() {
            return bugs.stream().filter(bug -> bug.verdict() == BugVerdict.CAUGHT).count();
        }
    }

    /**
     * A lesson as Results names it.
     *
     * @param title   the lesson's title, from its front-matter
     * @param address the address of the lesson's page
     */
    record LessonLink(String title, String address) {

        LessonLink {
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(address, "address");
        }
    }

    /**
     * One planted bug of the last run. A hidden bug is shown by its ID only, so it never has a hint.
     *
     * @param id      the bug's ID
     * @param verdict what the run did with it
     * @param hidden  whether it is a hidden bug
     * @param hint    the hint of a visible bug that escaped, or none
     */
    record BugEntry(String id, BugVerdict verdict, boolean hidden, Optional<String> hint) {

        BugEntry {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(verdict, "verdict");
            Objects.requireNonNull(hint, "hint");
        }

        /** The hint as a list of one, or an empty list, so the page shows it by iterating. */
        public List<String> hintShown() {
            return hint.stream().toList();
        }
    }

    /** What the last run did with a planted bug; each has its own words and its own sign. */
    enum BugVerdict {
        CAUGHT("verdict.caught", "sign-caught"),
        ESCAPED("verdict.escaped", "sign-escaped"),
        ERRORED("verdict.errored", "sign-errored");

        private final String words;
        private final String sign;

        BugVerdict(String words, String sign) {
            this.words = words;
            this.sign = sign;
        }

        /** The key of the verdict's words in messages.properties. */
        public String words() {
            return words;
        }

        /** The stylesheet's name for the verdict's sign, which stands beside the words. */
        public String sign() {
            return sign;
        }
    }

    /** Whether a run was graded (technical design 6.3); a run that was not, or that errored, says so. */
    enum RunState {
        GRADED(Optional.empty()),
        NOT_GRADED(Optional.of(new RunNote("run.not-graded", "run.not-graded.why", "sign-not-graded"))),
        ERRORED(Optional.of(new RunNote("run.errored", "run.errored.why", "sign-errored")));

        private final Optional<RunNote> note;

        RunState(Optional<RunNote> note) {
            this.note = note;
        }

        /** What the page says about the run, as a list of one, or an empty list for a graded run. */
        public List<RunNote> noteShown() {
            return note.stream().toList();
        }
    }

    /**
     * What the page says about a run that was not graded or errored.
     *
     * @param words the key of the state's words in messages.properties
     * @param why   the key of the sentence after them
     * @param sign  the stylesheet's name for the state's sign, which stands beside the words
     */
    record RunNote(String words, String why, String sign) {

        RunNote {
            Objects.requireNonNull(words, "words");
            Objects.requireNonNull(why, "why");
            Objects.requireNonNull(sign, "sign");
        }
    }
}

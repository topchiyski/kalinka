package academy.server.progress;

import academy.core.event.BugResult;
import academy.core.event.Verdict;

import java.util.List;

/**
 * What every attempt at one item adds up to: the first attempt's catch, whether some attempt completed the item,
 * the best attempt's catch, the best hidden catch and the largest attempt that caught every bug. Only the ingest
 * thread changes it.
 */
final class ItemAttempts {

    private Catch firstAttempt = Catch.NONE;
    private boolean attempted;
    private boolean complete;
    private Catch best = Catch.NONE;
    private Catch bestHiddenCaught = Catch.NONE;
    private int largestFullCatch;

    void add(List<BugResult> bugs) {
        List<BugResult> visible = bugs.stream().filter(bug -> !bug.hidden()).toList();
        List<BugResult> hidden = bugs.stream().filter(BugResult::hidden).toList();
        if (!attempted) {
            attempted = true;
            firstAttempt = caught(visible);
        }
        complete = complete || completes(visible, hidden);
        Catch hiddenCatch = caught(hidden);
        if (hiddenCatch.total() > 0 && (bestHiddenCaught.total() == 0 || hiddenCatch.caught() > bestHiddenCaught.caught())) {
            bestHiddenCaught = hiddenCatch;
        }
        Catch all = caught(bugs);
        if (all.caught() > best.caught() || best.total() == 0) {
            best = all;
        }
        if (!bugs.isEmpty() && all.caught() == all.total()) {
            largestFullCatch = Math.max(largestFullCatch, all.total());
        }
    }

    Catch firstAttempt() {
        return firstAttempt;
    }

    boolean complete() {
        return complete;
    }

    Catch bestHiddenCaught() {
        return bestHiddenCaught;
    }

    /** The evidence the skill card counts: each item's best attempt, never its latest (practice may undo it). */
    ItemEvidence evidence(String item) {
        return new ItemEvidence(item, best, bestHiddenCaught, largestFullCatch);
    }

    private static boolean completes(List<BugResult> visible, List<BugResult> hidden) {
        // TEST-CONDITION-API-08: every visible bug caught. A final project item shows none, so all of its
        // bugs count.
        List<BugResult> counted = visible.isEmpty() ? hidden : visible;
        return !counted.isEmpty() && caught(counted).caught() == counted.size();
    }

    private static Catch caught(List<BugResult> bugs) {
        int caught = (int) bugs.stream().filter(bug -> bug.verdict() == Verdict.CAUGHT).count();
        return new Catch(caught, bugs.size());
    }
}

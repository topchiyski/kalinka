package academy.server.progress;

import java.util.Objects;

/**
 * What the skill card may count for one item, over every attempt since the last reset.
 *
 * @param item             the item's current ID
 * @param best             the catch of the attempt that caught the most bugs, hidden ones included
 * @param bestHiddenCaught the best catch over the hidden bugs alone
 * @param largestFullCatch the number of bugs in the largest attempt that caught every one of them, or 0
 */
public record ItemEvidence(String item, Catch best, Catch bestHiddenCaught, int largestFullCatch) {

    public ItemEvidence {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(best, "best");
        Objects.requireNonNull(bestHiddenCaught, "bestHiddenCaught");
    }
}

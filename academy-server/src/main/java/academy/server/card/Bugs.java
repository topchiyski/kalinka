package academy.server.card;

import academy.server.catalog.CatalogItem;
import academy.server.progress.ItemEvidence;

import java.util.Map;

/**
 * What one item's evidence counts for on the card, measured against the catalog's bug counts for that item.
 *
 * @param caught          bugs caught in the item's best attempt, never more than the catalog has
 * @param hiddenCaught    the best hidden catch has every hidden bug the catalog lists
 * @param allCaughtAtOnce one attempt caught every bug the catalog lists, the hidden ones included
 */
record Bugs(int caught, boolean hiddenCaught, boolean allCaughtAtOnce) {

    static Bugs of(CatalogItem item, Map<String, ItemEvidence> evidence) {
        ItemEvidence found = evidence.get(item.id());
        if (found == null) {
            return new Bugs(0, item.hiddenBugs() == 0, false);
        }
        return new Bugs(Math.min(found.best().caught(), item.total()),
                found.bestHiddenCaught().caught() >= item.hiddenBugs(),
                item.total() > 0 && found.largestFullCatch() == item.total());
    }
}

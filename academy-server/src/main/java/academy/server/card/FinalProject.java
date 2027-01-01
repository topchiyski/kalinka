package academy.server.card;

import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.progress.ItemEvidence;

import java.util.List;
import java.util.Map;

/**
 * The course's final project on the skill card: the final project items, whose bugs are all hidden. They earn no
 * lesson's claim and have their own line.
 *
 * @param caught bugs caught, summed over the final project items' best attempts
 * @param total  every bug of the final project items, from the catalog
 * @param earned every final project item has one attempt that caught all of its bugs
 */
public record FinalProject(int caught, int total, boolean earned) {

    /** The final project of every lesson in the catalog; with no final project item it is 0 of 0 and not earned. */
    static FinalProject of(List<Lesson> lessons, Map<String, ItemEvidence> evidence) {
        List<CatalogItem> projectItems = lessons.stream().map(Lesson::items).flatMap(List::stream)
                .filter(CatalogItem::finalProject).toList();
        int caught = 0;
        int total = 0;
        boolean earned = !projectItems.isEmpty();
        for (CatalogItem projectItem : projectItems) {
            Bugs bugs = Bugs.of(projectItem, evidence);
            caught += bugs.caught();
            total += projectItem.total();
            earned &= bugs.allCaughtAtOnce();
        }
        return new FinalProject(caught, total, earned);
    }
}

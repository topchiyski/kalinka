package academy.server.catalog;

import java.util.List;
import java.util.Objects;

/**
 * One item of a lesson's front-matter: its ID, its type ({@code ex} for an exercise), the old IDs it replaces,
 * its visible and hidden bug counts, and whether it belongs to the course's final project.
 */
public record CatalogItem(String id, String type, List<String> aliases, int visibleBugs, int hiddenBugs,
                          boolean finalProject) {

    public CatalogItem {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        aliases = List.copyOf(aliases);
    }

    /** Every planted bug of the item, the hidden ones included. */
    public int total() {
        return visibleBugs + hiddenBugs;
    }
}

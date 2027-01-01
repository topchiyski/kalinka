package academy.server.catalog;

import java.util.List;
import java.util.Objects;

/** A lesson as its front-matter states it: the claim word for word, and every item in file order. */
public record Lesson(String id, String course, int order, String title, String claim, List<CatalogItem> items) {

    public Lesson {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(course, "course");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(claim, "claim");
        items = List.copyOf(items);
    }
}

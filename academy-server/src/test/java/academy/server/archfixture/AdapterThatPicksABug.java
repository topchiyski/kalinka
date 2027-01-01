package academy.server.archfixture;

import academy.shelf.ShelfApi;
import academy.shelf.ShelfRequest;
import academy.shelf.ShelfResponse;
import academy.shelf.bug.PlantedBug;

import java.util.List;
import java.util.Map;

/**
 * Breaks TEST-CONDITION-ARCHITECTURE-16: an adapter that hands a request to the Shelf and decides something about a
 * planted bug itself. Never run.
 */
public class AdapterThatPicksABug {

    ShelfResponse serve(ShelfApi shelf) {
        ShelfRequest request = new ShelfRequest("GET", "/shelf/books/1", "",
                Map.of("X-Academy-Bug", List.of(PlantedBug.LESSON_01_BOOK_GET_500.id())), new byte[0]);
        return shelf.answer(request);
    }
}

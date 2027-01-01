package academy.shelf.bug;

import java.util.List;

/**
 * Reads {@value #HEADER}, the header that selects a planted bug for one request. No header is the
 * bug-free Shelf; a known bug ID, with spaces around it ignored, selects that bug; anything else
 * is an unknown ID, which the Shelf refuses instead of falling back to the bug-free Shelf
 * (TEST-CONDITION-SHELF-03).
 */
public final class BugSelector {

    public static final String HEADER = "X-Academy-Bug";

    /** What one request's header selects. */
    public sealed interface Selection permits CorrectBuild, Selected, Unknown {
    }

    /** No header: the bug-free Shelf. */
    public record CorrectBuild() implements Selection {
    }

    /** A known bug ID: that planted bug. */
    public record Selected(PlantedBug bug) implements Selection {
    }

    /** An ID that no planted bug has, exactly as the client sent it. */
    public record Unknown(String id) implements Selection {
    }

    private BugSelector() {
    }

    /** The selection made by the values of {@value #HEADER}; only the first value counts. */
    public static Selection select(List<String> values) {
        if (values.isEmpty()) {
            return new CorrectBuild();
        }
        String id = values.getFirst();
        return PlantedBug.byId(id.strip()).<Selection>map(Selected::new).orElseGet(() -> new Unknown(id));
    }
}

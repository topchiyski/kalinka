package academy.junit.spi;

/** A Shelf whose start fails, as one would on a machine with no free port; ShelfAddress loads it by name. */
public final class FailingShelf {

    public static FailingShelf start() {
        throw new IllegalStateException("no port left");
    }

    public String baseUrl() {
        return "";
    }

    public void close() {
    }
}

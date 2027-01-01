package academy.shelf;

/**
 * How placing an order checks and lowers stock: as the Shelf API states it, or with one step broken.
 * Only the handler picks a broken step, for a planted bug; the Shelf's data never names a bug.
 */
enum Stocking {

    /** Each book's stock is checked against the sum of its lines, and lowered for all of them or for none. */
    STATED,

    /** A placed order lowers no stock. */
    NOT_LOWERED,

    /** No stock is checked: every order is placed, and a stock can go below 0. */
    UNCHECKED,

    /** A placed order lowers each book's stock twice. */
    LOWERED_TWICE,

    /** A refused order still lowers the stock of each book whose own lines fit it. */
    LOWERED_WHEN_REFUSED;

    /** How many times a placed order takes its quantities off the stock. */
    int timesLowered() {
        return switch (this) {
            case NOT_LOWERED -> 0;
            case LOWERED_TWICE -> 2;
            case STATED, UNCHECKED, LOWERED_WHEN_REFUSED -> 1;
        };
    }
}

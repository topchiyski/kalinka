package academy.shelf;

/**
 * How an order is priced: as the Shelf API states it, or with one step broken.
 * Only the handler picks a broken step, for a planted bug; the Shelf's data never names a bug.
 */
enum Pricing {

    /** Rules 1 to 4 as stated. */
    STATED,

    /** The discount needs a subtotal of more than 50.00, where the rule says 50.00 or more. */
    DISCOUNT_ABOVE_THE_THRESHOLD,

    /** A line's total is its unit price: the quantity is never read. */
    QUANTITY_UNREAD,

    /** The discount is cut off after two decimals instead of rounded half up. */
    DISCOUNT_CUT,

    /** The subtotal is the first line's total alone. */
    FIRST_LINE_ONLY
}

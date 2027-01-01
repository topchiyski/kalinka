package fixtures;

/** Keeps a static nested class that every class in the package can reach. */
class Basket {

    int quantity() {
        return new Item().quantity;
    }

    static final class Item {

        private int quantity;
    }
}

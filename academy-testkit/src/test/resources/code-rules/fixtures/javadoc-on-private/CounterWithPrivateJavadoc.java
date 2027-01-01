package fixtures;

/** A counter whose private field and method carry Javadoc that no reader of the type sees. */
class CounterWithPrivateJavadoc {

    /** The count so far. */
    private int count;

    int next() {
        advance();
        return count;
    }

    /** Adds one. */
    private void advance() {
        count++;
    }
}

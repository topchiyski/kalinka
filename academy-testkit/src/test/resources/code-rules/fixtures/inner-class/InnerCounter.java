package fixtures;

/** Counts with a member class that is not static and not a test group. */
class InnerCounter {

    private int count;

    private class Step {

        void advance() {
            count++;
        }
    }
}

package fixtures;

/** Counts with a class declared inside a method. */
class LocalStep {

    int count() {
        class Step {

            int next(int current) {
                return current + 1;
            }
        }
        return new Step().next(0);
    }
}

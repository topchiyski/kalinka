package fixtures;

/** The class that the test's list of console writers names for this file. */
final class LearnerConsole {

    private LearnerConsole() {
    }

    static void show(String line) {
        System.out.println(line);
    }
}

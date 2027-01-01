package fixtures;

/** The same class in a file that the test's list of console writers does not name. */
final class LearnerConsole {

    private LearnerConsole() {
    }

    static void show(String line) {
        System.out.println(line);
    }
}

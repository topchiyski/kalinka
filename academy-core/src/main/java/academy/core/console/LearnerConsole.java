package academy.core.console;

/**
 * The one place where Kalinka's product code shows a line to the learner on the console. Every other class logs
 * instead; the code rules check fails on any other print to System.out or System.err.
 */
public final class LearnerConsole {

    private LearnerConsole() {
    }

    /** Shows one line, as written, on the standard output. */
    public static void show(String line) {
        System.out.println(line);
    }
}

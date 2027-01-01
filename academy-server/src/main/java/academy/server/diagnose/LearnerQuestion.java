package academy.server.diagnose;

import java.io.Console;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Asks the person a yes or no question on the terminal. Only "y" or "yes", in any case, is a yes; anything else,
 * and a run with no terminal to answer in, is a no.
 */
final class LearnerQuestion {

    /** The line shown when no one can answer, so the person knows why nothing was added. */
    static final String NO_TERMINAL = "No terminal to answer in, so the answer is no.";

    private final Supplier<Optional<String>> answers;

    LearnerQuestion(Supplier<Optional<String>> answers) {
        this.answers = answers;
    }

    /** The question asked on this process's terminal. */
    static LearnerQuestion onTheTerminal() {
        return new LearnerQuestion(LearnerQuestion::answerOnTheTerminal);
    }

    /** Shows the question and returns true only for a yes. */
    boolean ask(String question, Consumer<String> console) {
        console.accept(question);
        Optional<String> answer = answers.get();
        if (answer.isEmpty()) {
            console.accept(NO_TERMINAL);
            return false;
        }
        String word = answer.get().strip().toLowerCase(Locale.ROOT);
        return word.equals("y") || word.equals("yes");
    }

    // A console that is not a terminal (input from a file or a pipe) cannot be asked; the end of input is no answer.
    private static Optional<String> answerOnTheTerminal() {
        Console console = System.console();
        if (console == null || !console.isTerminal()) {
            return Optional.empty();
        }
        return Optional.ofNullable(console.readLine());
    }
}

package fixtures;

import org.junit.jupiter.api.Nested;

import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/** Every shape the Java rules allow, in one file. */
public final class AllowedShapes {

    private final List<String> words = List.of("shelf", "book");

    /** The number of words, checked with AssertJ. */
    public int count() {
        assertThat(words).isNotEmpty();
        return words.size();
    }

    /** The length of the first word, with an unused lambda parameter and an unused catch parameter. */
    public int firstLength() {
        Function<String, Integer> one = _ -> 1;
        try {
            return words.getFirst().length() * one.apply("");
        } catch (RuntimeException _) {
            return 0;
        }
    }

    @Override
    public String toString() {
        return String.join(" ", words);
    }

    @Nested
    class WhenEmpty {

        boolean empty() {
            return words.isEmpty();
        }
    }

    private static final class Pair {

        private final int left;

        private Pair(int left) {
            this.left = left;
        }
    }

    private static final class Refusal extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private Refusal(String message) {
            super(message);
        }
    }

    private record Price(long cents) {

        private Price {
            if (cents < 0) {
                throw new Refusal("a price is never below zero");
            }
        }
    }

    private enum Size {
        SMALL {
            @Override
            String label() {
                return "small";
            }
        };

        abstract String label();
    }
}

/** Static methods only, in the one shape the rules allow. */
final class Rounding {

    private Rounding() {
    }

    static long rounded(double price) {
        return Math.round(price);
    }
}

/** A class with a class-level annotation is configured by a framework, whatever its members. */
@SuppressWarnings("unused")
class Configured {

    static void start() {
    }
}

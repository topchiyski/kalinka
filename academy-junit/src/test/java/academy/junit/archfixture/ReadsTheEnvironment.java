package academy.junit.archfixture;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Breaks TEST-CONDITION-ARCHITECTURE-12 through a method reference, which a check for calls alone would miss. Never
 * run.
 */
public class ReadsTheEnvironment {

    Supplier<Map<String, String>> environment() {
        return System::getenv;
    }
}

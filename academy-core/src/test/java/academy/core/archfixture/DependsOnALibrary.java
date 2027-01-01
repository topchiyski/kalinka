package academy.core.archfixture;

import org.junit.jupiter.api.Assertions;

/** Breaks TEST-CONDITION-ARCHITECTURE-08: depends on a library that is neither the JDK nor Jackson. Never run. */
public class DependsOnALibrary {

    void check() {
        Assertions.assertTrue(true);
    }
}

package fixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Checks a sum with JUnit's assertions, where a core test asserts with AssertJ. */
class ImportsJunitAssertions {

    void twoAndTwoMakeFour() {
        assertEquals(4, 2 + 2);
    }
}

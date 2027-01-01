package academy.restassured.lesson08;

import academy.junit.Anonymous;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * The final project of course rest-assured: the Orders feature, tested from its specification alone.
 * Specification: courses/api-rest-assured/shelf/shelf-api.md#orders
 * Lesson text:   courses/api-rest-assured/lessons/08-maintainable-suites-and-final-project.md
 *
 * Three areas, one method each: pricing, stock and access. Before any code, fill in the table of test cases at the
 * top of each method: the rule, the input, the expected result. It is your prediction: it shows which rule has no
 * row yet. Nothing reads it, and skipping it costs nothing. A run shows how many bugs you caught.
 * You may change @Test to @ParameterizedTest and add parameters before the spec parameter.
 */
class OrdersFinalProjectTest {

    /** Exercise 2, pricing, as the Orders specification states it. */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-2")
    void pricing(@Anonymous RequestSpecification anonymous) {
        // Table of test cases for exercise 2: write it before any code. Nothing reads it.
        // | rule | input | expected result |
        // |      |       |                 |

        fail("Not written yet: lesson 08, exercise 2"
                + " (rest-assured/08-maintainable-suites-and-final-project/exercise-2)");
    }

    /** Exercise 3, stock, as the Orders specification states it. */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-3")
    void stock(@Anonymous RequestSpecification anonymous) {
        // Table of test cases for exercise 3: write it before any code. Nothing reads it.
        // | rule | input | expected result |
        // |      |       |                 |

        fail("Not written yet: lesson 08, exercise 3"
                + " (rest-assured/08-maintainable-suites-and-final-project/exercise-3)");
    }

    /** Exercise 4, access, as the Orders specification states it. */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-4")
    void access(@Anonymous RequestSpecification anonymous) {
        // Table of test cases for exercise 4: write it before any code. Nothing reads it.
        // | rule | input | expected result |
        // |      |       |                 |

        fail("Not written yet: lesson 08, exercise 4"
                + " (rest-assured/08-maintainable-suites-and-final-project/exercise-4)");
    }
}

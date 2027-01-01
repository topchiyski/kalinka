package academy.junit;

import academy.junit.grading.PlantedBugExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Grades a lesson test by the planted bugs it catches.
 * The test runs against the bug-free Shelf and, when it passes there, once per planted bug of its item
 * (technical design 6.6, FUNCTIONAL-REQUIREMENT-14 to FUNCTIONAL-REQUIREMENT-17 and FUNCTIONAL-REQUIREMENT-42); it
 * needs {@link Lesson} on the same method and a plain {@code @Test}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@ExtendWith(PlantedBugExtension.class)
public @interface GradedAgainstBugs {

    /**
     * The item whose planted bugs grade this test, for example {@code "rest-assured/01-first-request/exercise-1"} on a
     * solution or a red test; empty means the test's own item. The runs are still printed and recorded under the
     * test's own item.
     */
    String of() default "";
}

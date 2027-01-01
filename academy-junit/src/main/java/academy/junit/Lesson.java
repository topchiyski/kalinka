package academy.junit;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.ResourceLock;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a lesson test and names its item, for example
 * {@code @Lesson("rest-assured/03-collections-and-pagination/exercise-2")}. The test can then ask for a ready
 * {@code RequestSpecification systemUnderTest} parameter and its result is recorded (technical design
 * FUNCTIONAL-REQUIREMENT-11, ENGINE-REQUIREMENT-1); lesson tests share one Shelf and REST Assured's static settings, so
 * they run one at a time, also when JUnit's parallel mode is on.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@ExtendWith(AcademyExtension.class)
@ResourceLock("academy.shelf")
public @interface Lesson {

    /**
     * The item ID in the form {@code <course>/<lesson number>-<lesson>/<kind>-<n>}, with kind one of theory,
     * example, bad-and-good-example, common-mistake, exercise, solution, takeaway, real-incident, prediction, red-test
     * (FUNCTIONAL-REQUIREMENT-41, ENGINE-REQUIREMENT-13); a malformed ID fails the test before it runs.
     */
    String value();
}

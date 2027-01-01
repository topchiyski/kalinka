package academy.junit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks the bad half of a bad and good example.
 * It must miss at least one planted bug (technical design FUNCTIONAL-REQUIREMENT-16, ENGINE-REQUIREMENT-6) and is
 * graded like any other {@link GradedAgainstBugs} test, so it stays red while bugs escape; its printed result and its
 * failure start with the label "this is the bad example".
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface BadExample {
}

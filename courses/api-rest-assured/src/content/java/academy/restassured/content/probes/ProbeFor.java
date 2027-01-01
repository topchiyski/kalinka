package academy.restassured.content.probes;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Names the planted bug a probe class is written for. A probe checks that one bug's symptom is
 * absent, so it fails under that bug and passes under every other. The grading engine runs a test
 * against the bugs of one item, so a probe has one test method per item that has bugs, all with
 * the same body. Public because the kill matrix in the parent package reads it.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ProbeFor {

    /** The planted bug's ID, for example {@code lesson-01-missing-500}. */
    String value();
}

package academy.testkit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The test condition a test implements, for example {@code @TestCase("TEST-CONDITION-LOG-03")}. The
 * ID is defined in a spec under docs/testing/ and cited in the traceability matrix.
 * {@link TestCaseDisplayNameGenerator} puts it at the start of the display name, so a red run
 * names the spec directly, and DocsConsistencyTest checks that every automated ID is used here.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE, ElementType.FIELD})
public @interface TestCase {

    /** The test condition ID, for example {@code TEST-CONDITION-LOG-03}. */
    String value();
}

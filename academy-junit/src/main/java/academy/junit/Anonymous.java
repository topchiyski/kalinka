package academy.junit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a {@code RequestSpecification} parameter that gets the systemUnderTest spec without the admin bearer token.
 * Apart from the token it is the same spec (technical design FUNCTIONAL-REQUIREMENT-12, ENGINE-REQUIREMENT-2); lesson
 * 07 uses it to teach signing in.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface Anonymous {
}

package academy.testkit;

import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.platform.commons.support.AnnotationSupport;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

/**
 * Prefixes a test's display name with its {@link TestCase} ID, for example
 * "TEST-CONDITION-ISOLATION-01 jsonlInMainResourcesFails()". Registered per module in
 * src/test/resources/junit-platform.properties through
 * {@code junit.jupiter.displayname.generator.default}.
 */
public class TestCaseDisplayNameGenerator extends DisplayNameGenerator.Standard {

    @Override
    public String generateDisplayNameForClass(Class<?> testClass) {
        return prefixed(AnnotationSupport.findAnnotation(testClass, TestCase.class),
                super.generateDisplayNameForClass(testClass));
    }

    @Override
    public String generateDisplayNameForNestedClass(List<Class<?>> enclosingInstanceTypes, Class<?> nestedClass) {
        return prefixed(AnnotationSupport.findAnnotation(nestedClass, TestCase.class),
                super.generateDisplayNameForNestedClass(enclosingInstanceTypes, nestedClass));
    }

    @Override
    public String generateDisplayNameForMethod(List<Class<?>> enclosingInstanceTypes, Class<?> testClass, Method testMethod) {
        return prefixed(AnnotationSupport.findAnnotation(testMethod, TestCase.class),
                super.generateDisplayNameForMethod(enclosingInstanceTypes, testClass, testMethod));
    }

    private static String prefixed(Optional<TestCase> testCase, String name) {
        return testCase.map(found -> found.value() + " " + name).orElse(name);
    }
}

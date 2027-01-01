package academy.junit;

import academy.junit.spi.ServerUrl;
import academy.junit.spi.ShelfAddress;
import io.restassured.RestAssured;
import io.restassured.filter.Filter;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.jupiter.api.extension.support.TypeBasedParameterResolver;
import org.junit.platform.commons.support.AnnotationSupport;

import java.util.List;
import java.util.Optional;

/**
 * Connects each lesson test to the Shelf at {@link ShelfAddress}.
 * It gives the test its {@code RequestSpecification} and, while the test runs, points REST Assured's static settings
 * at the Shelf, so any request selects the planted bug (FUNCTIONAL-REQUIREMENT-11 to FUNCTIONAL-REQUIREMENT-13,
 * ENGINE-REQUIREMENT-1 to ENGINE-REQUIREMENT-3, TEST-CONDITION-GRADER-08); it fails a test whose
 * {@code @Lesson} ID is malformed, and restores the static settings after the test, also when the test throws.
 * JUnit's base class decides which parameters it resolves: those of type {@code RequestSpecification}.
 */
public final class AcademyExtension extends TypeBasedParameterResolver<RequestSpecification>
        implements BeforeEachCallback, AfterEachCallback {

    private static final Namespace NAMESPACE = Namespace.create(AcademyExtension.class);
    private static final String SAVED = "saved static REST Assured settings";

    // REST Assured's static settings before the lesson test changed them.
    private record StaticSettings(Optional<RequestSpecification> specification, List<Filter> filters) {
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        Optional<Lesson> lesson = AnnotationSupport.findAnnotation(context.getTestMethod(), Lesson.class);
        if (lesson.isEmpty()) {
            return;
        }
        if (!LessonId.isValid(lesson.get().value())) {
            throw new IllegalArgumentException(LessonId.problem(lesson.get().value()));
        }
        ServerUrl url = ShelfAddress.resolved();
        context.getStore(NAMESPACE).put(SAVED, new StaticSettings(
                Optional.ofNullable(RestAssured.requestSpecification), List.copyOf(RestAssured.filters())));
        // Anonymous, not admin: every new RequestSpecBuilder starts from this spec and its filters, so an admin
        // spec here would put the admin token on the @Anonymous spec too (FUNCTIONAL-REQUIREMENT-12).
        RestAssured.requestSpecification = ShelfSpecifications.anonymous(url);
        RestAssured.filters(new BugHeaderFilter());
    }

    @Override
    public void afterEach(ExtensionContext context) {
        StaticSettings saved = context.getStore(NAMESPACE).remove(SAVED, StaticSettings.class);
        if (saved == null) {
            return;
        }
        RestAssured.requestSpecification = saved.specification().orElse(null);
        RestAssured.replaceFiltersWith(saved.filters());
    }

    @Override
    public RequestSpecification resolveParameter(ParameterContext parameterContext,
                                                 ExtensionContext extensionContext) {
        ServerUrl url;
        try {
            url = ShelfAddress.resolved();
        } catch (IllegalArgumentException invalid) {
            throw new ParameterResolutionException(invalid.getMessage(), invalid);
        }
        return parameterContext.isAnnotated(Anonymous.class)
                ? ShelfSpecifications.anonymous(url)
                : ShelfSpecifications.admin(url, TokenCache.shared());
    }
}

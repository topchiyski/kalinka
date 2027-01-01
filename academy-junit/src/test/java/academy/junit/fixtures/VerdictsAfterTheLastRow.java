package academy.junit.fixtures;

import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;

import static academy.junit.spi.BugReportKeys.entry;

/**
 * Stands in for the grading engine on a parameterized lesson: the first row puts a resource in
 * the store of the parameterized test itself, and when that store closes after the last row, the
 * resource publishes two verdicts on the test's own node and fails it, as an escaped bug does.
 */
public final class VerdictsAfterTheLastRow implements BeforeEachCallback {

    /** The message the parameterized test fails with after its last row. */
    public static final String FAILURE = "Lesson 03, exercise 5: 1 of 2 bugs caught";

    private static final Namespace NAMESPACE = Namespace.create(VerdictsAfterTheLastRow.class);

    @Override
    public void beforeEach(ExtensionContext row) {
        ExtensionContext exercise = row.getParent().orElseThrow();
        exercise.getStore(NAMESPACE).computeIfAbsent("verdicts", key -> new Verdicts(exercise), Verdicts.class);
    }

    /** Publishes on the parameterized test's node when its store closes. */
    private record Verdicts(ExtensionContext exercise) implements AutoCloseable {

        @Override
        public void close() {
            exercise.publishReportEntry(entry("bug-caught", "CAUGHT", false, null, null));
            exercise.publishReportEntry(entry("bug-escaped", "ESCAPED", false, "Check the body", null));
            throw new AssertionError(FAILURE);
        }
    }
}

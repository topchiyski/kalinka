package academy.testkit.coderules;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The rows that decide which rule groups apply to a Java file, by its path from the repository root. The first
 * row that matches wins; a file that no row matches is a finding of its own.
 */
final class PathTable {

    private static final Set<RuleGroup> CORE_MAIN = Set.copyOf(EnumSet.of(RuleGroup.READABLE_JAVA,
            RuleGroup.PRIVATE_NESTED_CLASSES, RuleGroup.JAVADOC, RuleGroup.NO_CONSOLE_PRINT));
    private static final Set<RuleGroup> CORE_TEST =
            Set.copyOf(EnumSet.of(RuleGroup.ASSERTJ_ONLY, RuleGroup.READABLE_JAVA, RuleGroup.PRIVATE_NESTED_CLASSES));
    private static final Set<RuleGroup> CLIENT = Set.of(RuleGroup.READABLE_JAVA);
    private static final Set<RuleGroup> NO_RULE = Set.of();

    private final List<Row> rows;

    private PathTable(List<Row> rows) {
        this.rows = rows;
    }

    /** The rows of this repository. */
    static PathTable ofThisRepository() {
        return new PathTable(List.of(
                // Breaking fixtures, of these rules and of other checks: each is read only by its own test.
                row("academy-testkit/src/test/resources/(code-rules/fixtures|plain-names/fixtures|docs-fixtures)/.+",
                        NO_RULE),
                // The lesson linter's fixtures stand in for a course's lesson code.
                row("academy-testkit/src/test/resources/lesson-fixtures/.+", CLIENT),
                // It imports JUnit's assertions so that the dependency rule has a class to fail on.
                row("academy-core/src/test/java/academy/core/archfixture/DependsOnALibrary\\.java",
                        Set.copyOf(EnumSet.of(RuleGroup.READABLE_JAVA, RuleGroup.PRIVATE_NESTED_CLASSES))),
                // Learner tests that the grading engine's own tests run: they assert as a learner does.
                row("academy-junit/src/test/java/academy/junit/fixtures/.+", CLIENT),
                row("courses/api-rest-assured/src/content/java/academy/restassured/content/(fixtures|probes)/.+",
                        CLIENT),
                row("academy-[a-z]+/src/main/java/.+", CORE_MAIN),
                row("academy-[a-z]+/src/test/java/.+", CORE_TEST),
                // The course's own checks are core tests.
                row("courses/api-rest-assured/src/content/java/.+", CORE_TEST),
                // Kalinka's own launcher is product code.
                row("tools/launcher/.+", CORE_MAIN),
                // The learner's code: each course's tests and solutions.
                row("courses/[^/]+/src/(test|solutions)/.+", CLIENT)));
    }

    /** The rule groups for one file, or empty when no row names it. */
    Optional<Set<RuleGroup>> groupsFor(String path) {
        return rows.stream()
                .filter(row -> row.path().matcher(path).matches())
                .findFirst()
                .map(Row::groups);
    }

    private static Row row(String path, Set<RuleGroup> groups) {
        return new Row(Pattern.compile(path), groups);
    }

    private record Row(Pattern path, Set<RuleGroup> groups) {
    }
}

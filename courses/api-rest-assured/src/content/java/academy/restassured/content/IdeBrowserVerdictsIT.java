package academy.restassured.content;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import academy.restassured.content.GradedRunner.BugVerdict;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * The results page shows what the IDE shows (docs/testing/test-design/content-and-lessons.md#planted-bug-proofs):
 * each graded run of every lesson runs the way an IDE runs it and is recorded, the server reads it
 * from this check's own academy home, and the row the page renders is compared with the IDE, field
 * by field, over HTTP as the page reads it.
 */
@ExtendWith(AcademyServerProcess.class)
class IdeBrowserVerdictsIT {

    static final Duration PAGE_LIMIT = Duration.ofSeconds(10);
    static final Set<String> LESSONS = Set.of("01", "02", "03", "04", "05", "06", "07", "08");

    private static final Pattern LESSON_NUMBER = Pattern.compile("^[a-z][a-z0-9-]*/([0-9]{2})-");
    private static final String EXAMPLE_PAIR = "/bad-and-good-example-";

    @ParameterizedTest(name = "{0}")
    @MethodSource("gradedRuns")
    @TestCase("TEST-CONDITION-CONTENT-25")
    void eachGradedRunShowsTheSameOnThePage(String test, Method method) throws IOException, InterruptedException {
        String item = method.getAnnotation(Lesson.class).value();
        long attemptsBefore = rowOf(item).map(PageRow::attempts).orElse(0L);

        IdeRun ide = RecordedRunner.run(method);
        PageRow page = awaitRow(item, attemptsBefore + 1);

        List<String> differences = VerdictComparison.differences(item, ide, page);
        System.out.print(ide.printed());
        System.out.println("TEST-CONDITION-CONTENT-25 | " + item + " | " + ide.test() + " | IDE: " + ide.status()
                + ", " + verdictsOf(ide.verdicts()) + " | page: " + page.lastStatus() + ", "
                + verdictsOf(page.bugs()) + " | " + (differences.isEmpty() ? "same" : "different"));
        assertThat(differences).as(() -> "the results page differs from the IDE for " + test).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-25")
    void everyLessonHasAGradedRunOnThePageCheck() {
        Set<String> covered = gradedRuns().map(arguments -> (Method) arguments.get()[1])
                .map(method -> lessonOf(method.getAnnotation(Lesson.class).value()))
                .collect(Collectors.toCollection(TreeSet::new));

        assertThat(covered).as("the lessons whose graded runs this check compares").isEqualTo(new TreeSet<>(LESSONS));
    }

    /**
     * Every graded run a learner can make with the code as shipped or as solved: each reference solution (of an
     * exercise, the final project or a red test) and each test of a bad and good example. The learner's own
     * scaffolds fail on purpose until written, so they are not here.
     */
    static Stream<Arguments> gradedRuns() {
        return GradedRunner.lessonTests().stream()
                .filter(IdeBrowserVerdictsIT::isGradedRun)
                .map(method -> Arguments.of(GradedRunner.nameOf(method), method));
    }

    private static boolean isGradedRun(Method method) {
        if (!method.isAnnotationPresent(GradedAgainstBugs.class) || !method.isAnnotationPresent(Lesson.class)) {
            return false;
        }
        return method.getDeclaringClass().getSimpleName().endsWith("SolutionTest")
                || method.getAnnotation(Lesson.class).value().contains(EXAMPLE_PAIR);
    }

    private static String lessonOf(String item) {
        Matcher number = LESSON_NUMBER.matcher(item);
        if (!number.find()) {
            throw new IllegalArgumentException("No lesson number in the item " + item);
        }
        return number.group(1);
    }

    private static PageRow awaitRow(String item, long attempts) throws IOException, InterruptedException {
        long deadline = System.nanoTime() + PAGE_LIMIT.toNanos();
        while (System.nanoTime() < deadline) {
            Optional<PageRow> row = rowOf(item);
            if (row.isPresent() && row.get().attempts() == attempts) {
                return row.get();
            }
            Thread.sleep(10);
        }
        return fail("The page did not show attempt " + attempts + " of " + item + " within "
                + PAGE_LIMIT.toSeconds() + " s; see " + AcademyServerProcess.LOG.toAbsolutePath());
    }

    private static Optional<PageRow> rowOf(String item) throws IOException, InterruptedException {
        return PageRow.of(AcademyServerProcess.progress(), item);
    }

    private static String verdictsOf(List<BugVerdict> verdicts) {
        return verdicts.stream()
                .map(verdict -> verdict.bug() + " " + verdict.verdict() + (verdict.hidden() ? " (hidden)" : "")
                        + verdict.hint().map(hint -> " hint").orElse(""))
                .collect(Collectors.joining(", "));
    }
}

package academy.testkit;

import academy.testkit.DocsChecker.Finding;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

/**
 * The lesson linter (docs/testing/test-design/content-and-lessons.md#lesson-contract-checks).
 * {@link RealCourse} lints every lesson of the course; {@link Rules} proves each lint rule on a
 * copy of a fixture course that passes every rule, with one edit that breaks exactly that rule.
 */
class LessonContractCheckTest {

    static final String COURSE = "courses/api-rest-assured";
    static final String KNOWN = "academy-testkit/src/test/resources/known-lesson-findings.txt";
    static final String FIXTURE = "academy-testkit/src/test/resources/lesson-fixtures/good";
    static final String LESSON = "lessons/01-fixture-lesson.md";
    static final String SOLUTION_PAGE = "solutions/01-fixture-lesson.md";
    static final String EXAMPLES = "src/test/java/academy/fixture/lesson01/FixtureExamplesTest.java";
    static final String EXERCISE = "src/test/java/academy/fixture/lesson01/FixtureExerciseTest.java";
    static final String DIAGNOSIS = "src/test/java/academy/fixture/lesson01/FixtureDiagnosisTest.java";
    static final String SOLUTION = "src/solutions/java/academy/fixture/lesson01/FixtureSolutionTest.java";
    static final String CATALOG = "authoring/planted-bug-catalog.md";

    @Nested
    class RealCourse {

        final Path root = RepoRoot.find();
        final LessonContractCheck check = new LessonContractCheck(root.resolve(COURSE),
                Ledger.read(root.resolve(KNOWN)));

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void everyLessonPassesTheRulesItIsUnderBesidesTheKnownFindings() {
            assertThat(check.findings()).as("lint findings in %s", COURSE).isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void everyKnownFindingIsStillReported() {
            assertThat(check.staleKnownFindings()).as("stale lines of %s", KNOWN).isEmpty();
        }
    }

    @Nested
    class Rules {

        @TempDir
        Path course;

        @BeforeEach
        void copyGoodFixture() throws IOException {
            Path source = RepoRoot.find().resolve(FIXTURE);
            try (Stream<Path> walk = Files.walk(source)) {
                walk.forEach(path -> copy(path, course.resolve(source.relativize(path).toString())));
            }
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void theGoodFixturePassesEveryRule() {
            assertThat(findings()).as("lint findings of the unedited good fixture").isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule01_failsWhenTheIdDoesNotMatchTheFileName() {
            replace(LESSON, "id: fixture/01-fixture-lesson\n", "id: fixture/02-fixture-lesson\n");

            assertThat(ruleKeys()).as("rule and key of each finding when the id does not match the file name")
                    .containsExactly(tuple("LESSON-RULE-01", "fixture/02-fixture-lesson id"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule01_failsWhenTheIdIsInTheOldDottedForm() {
            replace(LESSON, "id: fixture/01-fixture-lesson\n", "id: fixture.01\n");

            assertThat(ruleKeys()).as("rule and key of each finding when the id is not <course>/<file name>")
                    .containsExactly(tuple("LESSON-RULE-01", "fixture.01 id"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule01_failsWhenTheLessonHasNoContractKey() {
            replace(LESSON, "contract: 2\n", "");

            assertThat(findings()).as("findings when the lesson has no contract key").singleElement()
                    .satisfies(finding -> {
                assertThat(tuple(finding.rule(), finding.key())).as("rule and key of the missing contract finding")
                        .isEqualTo(tuple("LESSON-RULE-01", "fixture/01-fixture-lesson contract"));
                assertThat(finding.message()).as("the message names the lesson file").contains(LESSON);
            });
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule01_failsWhenTheOrderDoesNotMatchTheFileName() {
            replace(LESSON, "order: 1\n", "order: 2\n");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-01", "fixture/01-fixture-lesson order"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule02_failsWhenTheTheoryHasMoreThan300Words() {
            replace(LESSON, "A test is a question with a wrong answer.", "A test is a question with a wrong answer."
                    + " One word.".repeat(150)); // short sentences, so only LESSON-RULE-02 speaks

            assertThat(ruleKeys()).as("rule and key of each finding when the theory has more than 300 words")
                    .containsExactly(tuple("LESSON-RULE-02", "fixture/01-fixture-lesson/theory-1 words"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule02_failsWhenNoHeadingCarriesTheTheoryLabel() {
            replace(LESSON, "## Theory\n", "## Background\n");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-02", "fixture/01-fixture-lesson/theory-1 section"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule03_failsWhenAnExampleItemHasNoTest() {
            replace(EXAMPLES, "    @Lesson(\"fixture/01-fixture-lesson/example-1\")\n", "");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-03", "fixture/01-fixture-lesson/example-1 test"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule03_failsWhenTheLessonListsNoExample() {
            replace(LESSON, "  - { id: fixture/01-fixture-lesson/example-1, type: example }\n", "");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-03", "fixture/01-fixture-lesson example"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule04_failsWhenThePairHasNoWhyParagraph() {
            replace(LESSON, "**Why.** The bad test", "The bad test");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-04", "fixture/01-fixture-lesson/bad-and-good-example-1 why"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule04_failsWhenThePageShowsNoBadHalf() {
            replace(LESSON, "// BAD: it can never fail.\n", "");

            assertThat(ruleKeys())
                    .containsExactly(
                            tuple("LESSON-RULE-04", "fixture/01-fixture-lesson/bad-and-good-example-1 bad-half"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule04_failsWhenTheCodeHasNoBadExampleTest() {
            replace(EXAMPLES, "    @BadExample\n", "");

            assertThat(ruleKeys()).containsExactly(
                    tuple("LESSON-RULE-04", "fixture/01-fixture-lesson/bad-and-good-example-1 bad-example-test"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule05_failsWhenAMistakeHasNoBoldLead() {
            replace(LESSON, "**Mistake 1: Asserting on habit.**", "**Asserting on habit.**");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-05", "fixture/01-fixture-lesson/common-mistake-1 lead"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule05_failsWhenAMistakeLeadHasNoNumber() {
            replace(LESSON, "**Mistake 1: Asserting on habit.**", "**Mistake: Asserting on habit.**");

            assertThat(ruleKeys()).as("rule and key of each finding when the only mistake's lead has no number")
                    .containsExactly(tuple("LESSON-RULE-05", "fixture/01-fixture-lesson/common-mistake-1 lead"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule05_failsWhenTheLessonListsNoMistake() {
            replace(LESSON, "  - { id: fixture/01-fixture-lesson/common-mistake-1, type: common-mistake }\n", "");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-05", "fixture/01-fixture-lesson mistake"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule06_failsWhenTheTodoNamesAMatcher() {
            replace(EXERCISE, "and check the status.", "and check it with equalTo(404).");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-06", "fixture/01-fixture-lesson/exercise-1 equalTo"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule06_failsWhenALineThatContinuesTheTodoNamesAMatcher() {
            replace(EXERCISE, "reads this line)\n",
                    "reads this line)\n        //       Then use hasItem on the list.\n");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-06", "fixture/01-fixture-lesson/exercise-1 hasItem"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule06_failsWhenTheTodoCallsAMatcherThatIsAPlainWord() {
            replace(EXERCISE, "and check the status.", "and check it is(404).");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-06", "fixture/01-fixture-lesson/exercise-1 is"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule06_aPlainWordWithoutACallIsNotAMatcherName() {
            replace(EXERCISE, "and check the status.", "and check that it is not 200.");

            assertThat(findings()).isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule06_failsWhenTheScaffoldHasNoTodo() {
            replace(EXERCISE, "// TODO: send", "// Send"); // a fixture edit: it removes the TODO the linter looks for

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-06", "fixture/01-fixture-lesson/exercise-1 todo"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule06_aFinalProjectExerciseNeedsNoTodo() {
            replace(LESSON, "    type: exercise\n", "    type: exercise\n    finalProject: true\n");
            replace(EXERCISE, "// TODO: send", "// Send"); // a fixture edit: it removes the TODO the linter looks for

            assertThat(findings()).isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule07_failsWhenTheSolutionPageGivesNoReasoning() {
            replace(SOLUTION_PAGE, "## Reasoning path", "## Notes");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-07", "fixture/01-fixture-lesson/solution-1 reasoning"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule07_failsWhenNoLinkedPageHasTheSolutionHeading() {
            replace(SOLUTION_PAGE, "# Solution: unknown id returns 404", "# Unknown id returns 404");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-07", "fixture/01-fixture-lesson/solution-1 page"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule07_failsWhenTheReasoningComesAfterTheNextSolution() {
            replace(SOLUTION_PAGE, "## Reasoning path", "## Solution 2: another case\n\n## Reasoning path");

            assertThat(ruleKeys()).as("rule and key of each finding when the reasoning belongs to the next solution")
                    .containsExactly(tuple("LESSON-RULE-07", "fixture/01-fixture-lesson/solution-1 reasoning"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule07_failsWhenNoSolutionTestCarriesTheId() {
            replace(SOLUTION, "    @Lesson(\"fixture/01-fixture-lesson/solution-1\")\n", "");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-07", "fixture/01-fixture-lesson/solution-1 solution-test"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule08_failsWhenTheTakeawaysHaveMoreThanThreeBullets() {
            replace(LESSON, "- Check the exact code the rule gives.\n",
                    "- Check the exact code.\n- Name a bug first.\n- Use the spec.\n- Read the message.\n");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-08", "fixture/01-fixture-lesson/takeaway-1 bullets"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule08_failsWhenTheTakeawaysHaveNoBullet() {
            replace(LESSON, "- Check the exact code the rule gives.\n", "Check the exact code the rule gives.\n");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-08", "fixture/01-fixture-lesson/takeaway-1 bullets"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule08_failsWhenNoHeadingCarriesTheTakeawaysLabel() {
            replace(LESSON, "## Takeaways\n", "## What to keep\n");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-08", "fixture/01-fixture-lesson/takeaway-1 section"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule09_failsWhenNoYouWillUseLineFollowsTheTitle() {
            replace(LESSON, "You will use: a first request, status codes\n\n", "");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-09", "fixture/01-fixture-lesson uses-line"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule09_failsWhenTheFrontMatterHasNoUses() {
            replace(LESSON, "uses: a first request, status codes\n", "");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-09", "fixture/01-fixture-lesson uses"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule10_failsWhenTheCaseHasNoCheckedDate() {
            replace(LESSON, "checked: 2026-11-29", "checked: last week");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-10", "fixture/01-fixture-lesson case"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule10_failsWhenNoHeadingCarriesTheRealIncidentLabel() {
            replace(LESSON, "## Real incident\n", "## A real incident\n");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-10", "fixture/01-fixture-lesson/real-incident-1 section"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule10_failsWhenTheRealIncidentHasMoreThan120Words() {
            replace(LESSON, "The source says the fix was one line.", "The source says the fix was one line."
                    + " One more fact.".repeat(40));

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-10", "fixture/01-fixture-lesson/real-incident-1 words"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule11_failsWhenTheScaffoldHasNoThirdNumberedLine() {
            replace(EXERCISE, "        // 3.\n", "");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-11", "fixture/01-fixture-lesson/exercise-1 prediction-block"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule11_acceptsAFilledInPredictionBlock() {
            replace(EXERCISE, "        // 1.\n", "        // 1. a status of 200\n");
            replace(EXERCISE, "        // 2.\n", "        // 2. an empty body\n");
            replace(EXERCISE, "        // 3.\n", "        // 3. the wrong book\n");

            assertThat(findings()).as("findings when the learner has written all three predictions").isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule11_failsWhenThePredictionLineNamesAnotherLesson() {
            replace(EXERCISE, "// Prediction for lesson 01:", "// Prediction for lesson 02:");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-11", "fixture/01-fixture-lesson/exercise-1 prediction-block"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule11_failsWhenNoPredictionHeadingComesBeforeTheExercise() {
            replace(LESSON, "## Prediction\n", "## Before you start\n");

            assertThat(ruleKeys())
                    .containsExactly(
                            tuple("LESSON-RULE-11", "fixture/01-fixture-lesson/exercise-1 prediction-section"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void aHeadingWithItsLabelAndAColonCarriesTheItem() {
            replace(LESSON, "## Exercise\n", "## Exercise: an unknown id\n");

            assertThat(findings()).as("findings when the exercise heading is its label, a colon and a title")
                    .isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void aNumberedHeadingDoesNotCarryTheOnlyItemOfItsKind() {
            replace(LESSON, "## Exercise\n", "## Exercise 1\n");

            assertThat(ruleKeys()).as("rule and key of each finding when the lesson's only exercise is numbered")
                    .containsExactly(
                            tuple("LESSON-RULE-11", "fixture/01-fixture-lesson/exercise-1 prediction-section"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void theHeadingOfExerciseTenDoesNotCarryExerciseOne() {
            replace(LESSON, "    hiddenBugs: 1\n",
                    "    hiddenBugs: 1\n"
                            + "  - { id: fixture/01-fixture-lesson/exercise-10, type: exercise,"
                            + " finalProject: true }\n");
            replace(LESSON, "## Exercise\n", "## Exercise 10\n");

            assertThat(ruleKeys()).as("rule and key of each finding when only exercise 10 has a heading")
                    .containsExactly(
                            tuple("LESSON-RULE-11", "fixture/01-fixture-lesson/exercise-1 prediction-section"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule12_failsWhenTheDiagnosisTestDoesNotBorrowTheExercisesBugs() {
            replace(DIAGNOSIS, "@GradedAgainstBugs(of = \"fixture/01-fixture-lesson/exercise-1\")",
                    "@GradedAgainstBugs");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-12", "fixture/01-fixture-lesson/red-test-1 test"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule12_failsWhenTheDiagnosisNamesNoExerciseOfTheLesson() {
            replace(LESSON, "type: red-test, of: fixture/01-fixture-lesson/exercise-1",
                    "type: red-test, of: fixture/01-fixture-lesson/exercise-9");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-12", "fixture/01-fixture-lesson/red-test-1 of"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule12_failsWhenTheDiagnosisComesBeforeTheExercise() {
            replace(LESSON, "## Red test\n\nThis test is red with an expired token. "
                    + "Say why in one line, then repair it.\n\n", "");
            replace(LESSON, "## Prediction\n", "## Red test\n\nRead it.\n\n## Prediction\n");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-12", "fixture/01-fixture-lesson/red-test-1 position"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule13_failsWhenTheClaimDoesNotStartWithICan() {
            replace(LESSON, "I can write a test that tells", "You can write a test that tells");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-13", "fixture/01-fixture-lesson claim"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule13_failsWhenTheClaimIsMoreThanOneSentence() {
            replace(LESSON, "from a wrong one.", "from a wrong one. I can also read the message.");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-13", "fixture/01-fixture-lesson claim"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule13_failsWhenTheLessonDoesNotCloseWithTheClaim() {
            replace(LESSON, "I can write a test that tells the right status code from a wrong one.\n\n## Resources",
                    "## Resources");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-13", "fixture/01-fixture-lesson claim-close"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule14_failsWhenAHiddenBugIdDescribesTheBug() {
            replace(CATALOG, "`fixture-01-hidden-bug-1`", "`fixture-01-cold-400`");

            assertThat(ruleKeys()).containsExactly(
                    tuple("LESSON-RULE-14", "fixture/01-fixture-lesson/exercise-1 fixture-01-cold-400"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule14_failsWhenAHiddenBugIdNamesAnotherLesson() {
            replace(CATALOG, "`fixture-01-hidden-bug-1`", "`fixture-02-hidden-bug-1`");

            assertThat(ruleKeys()).containsExactly(
                    tuple("LESSON-RULE-14", "fixture/01-fixture-lesson/exercise-1 fixture-02-hidden-bug-1"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule14_failsWhenTheFrontMatterNamesABug() {
            replace(LESSON, "    hiddenBugs: 1\n", "    hiddenBugs: 1\n    bugs: fixture-01-missing-200\n");

            assertThat(ruleKeys()).containsExactly(
                    tuple("LESSON-RULE-14", "fixture/01-fixture-lesson/exercise-1 fixture-01-missing-200"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule14_failsWhenACountIsNotANumber() {
            replace(LESSON, "    visibleBugs: 3\n", "    visibleBugs: three\n");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-14", "fixture/01-fixture-lesson/exercise-1 visibleBugs"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule15_failsWhenAProseSentenceHasMoreThan25Words() {
            replace(LESSON, "A test is a question with a wrong answer.", "A test is a question with a wrong answer and"
                    + " one more word".repeat(6) + ".");

            assertThat(ruleKeys()).containsExactly(
                    tuple("LESSON-RULE-15", "fixture/01-fixture-lesson lessons/01-fixture-lesson.md:47"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule15_alsoReadsTheSolutionPageTheLessonLinks() {
            replace(SOLUTION_PAGE, "The rule says an unknown id returns 404.", "The rule says an unknown id returns 404"
                    + " and one more word".repeat(6) + ".");

            assertThat(ruleKeys()).containsExactly(
                    tuple("LESSON-RULE-15", "fixture/01-fixture-lesson solutions/01-fixture-lesson.md:7"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule16_failsOnAPressurePhraseWrittenWithACurlyApostrophe() {
            replace(LESSON, "Write the test for an unknown id.",
                    "Write the test for an unknown id. You’re a quitter if you stop now.");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-16", "fixture/01-fixture-lesson quitter"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule16_readsTheFrontMatterTitle() {
            replace(LESSON, "title: A fixture lesson for the lesson linter", "title: Last chance to learn the linter");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-16", "fixture/01-fixture-lesson last-chance"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule16_alsoReadsTheSolutionPageTheLessonLinks() {
            replace(SOLUTION_PAGE, "Only the exact code", "Hurry: only the exact code");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-16", "fixture/01-fixture-lesson hurry"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule16_leavesInlineCodeOut() {
            replace(LESSON, "Write the test for an unknown id.", "Write the test for an unknown id, not `hurry()`.");

            assertThat(findings()).isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule17_failsWhenTheLessonPraisesThePerson() {
            replace(LESSON, "Write the test for an unknown id.",
                    "Write the test for an unknown id. You are a natural.");

            assertThat(ruleKeys())
                    .containsExactly(tuple("LESSON-RULE-17", "fixture/01-fixture-lesson you-are-a-natural"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void lessonRule17_alsoReadsTheSolutionPageTheLessonLinks() {
            replace(SOLUTION_PAGE, "Only the exact code", "Shame on you for peeking. Only the exact code");

            assertThat(ruleKeys()).containsExactly(tuple("LESSON-RULE-17", "fixture/01-fixture-lesson shame-on-you"));
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void aKnownFindingIsLeftOut() throws IOException {
            replace(LESSON, "order: 1\n", "order: 2\n");

            LessonContractCheck check = new LessonContractCheck(course,
                    known("LESSON-RULE-01 fixture/01-fixture-lesson order the order\n"));

            assertThat(check.findings()).isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-01")
        void aKnownFindingTheLinterNoLongerReportsIsStale() throws IOException {
            LessonContractCheck check = new LessonContractCheck(course,
                    known("LESSON-RULE-01 fixture/01-fixture-lesson id not a finding\n"));

            assertThat(check.staleKnownFindings()).extracting(Finding::key)
                    .containsExactly("fixture/01-fixture-lesson id");
        }

        private Ledger known(String lines) throws IOException {
            return Ledger.read(Files.writeString(course.resolve("known.txt"), lines));
        }

        private List<Finding> findings() {
            return new LessonContractCheck(course, Ledger.empty()).findings();
        }

        private List<Tuple> ruleKeys() {
            return findings().stream().map(finding -> tuple(finding.rule(), finding.key())).toList();
        }

        private void replace(String file, String from, String to) {
            Path path = course.resolve(file);
            try {
                String text = Files.readString(path).replace("\r\n", "\n");
                assertThat(text).as("fixture %s contains the text to replace", file).contains(from);
                Files.writeString(path, text.replace(from, to));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }

        private static void copy(Path from, Path to) {
            try {
                if (Files.isDirectory(from)) {
                    Files.createDirectories(to);
                } else {
                    Files.copy(from, to);
                }
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}

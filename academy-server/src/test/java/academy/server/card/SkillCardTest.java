package academy.server.card;

import academy.core.event.Verdict;
import academy.server.progress.ReadModel;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;
import java.util.stream.Stream;

import static academy.server.card.FixtureLearners.COURSE;
import static academy.server.card.FixtureLearners.attempt;
import static academy.server.card.FixtureLearners.finished;
import static academy.server.card.FixtureLearners.visible;
import static org.assertj.core.api.Assertions.assertThat;

/** The skill card on the real course catalog: only bugs really caught, best attempt, hidden bugs required. */
class SkillCardTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String CLAIM_01 = "I can write an API test that tells the right answer from a wrong status "
            + "code.";
    private static final String CLAIM_02 = "I can assert values and types in a JSON response, so a field with the "
            + "right name but wrong content fails my test.";
    private static final String CLAIM_03 = "I can test a paged list so that a missing, extra or miscounted item fails "
            + "my test.";
    private static final String CLAIM_04 = "I can read a created resource back from its Location header and catch a "
            + "field that was not stored as sent.";
    private static final String CLAIM_05 = "I can turn a length or range rule into partition and boundary cases.";
    private static final String CLAIM_06 = "I can test a partial update for what changed and what did not change.";
    private static final String CLAIM_07 = "I can turn an access rule into a matrix of callers and status codes, and "
            + "tell \"not signed in\" from \"not allowed\".";
    private static final String CLAIM_08 = "I can pin a response's shape with a JSON schema, so a missing field, a "
            + "wrong type or one broken list item fails my test.";
    private static final String EARNED = " (caught 4 of 4 planted bugs, the hidden ones included)";
    private static final String FINAL_PROJECT_LINE = "Final project: caught 13 of 13 bugs, all hidden";
    private static final String NOTE = "Practice evidence from my own machine.";
    private static final String CREDIT = "Kalinka, by Stoyan Topchiyski";
    private static final String TEXT_A = String.join("\n", CLAIM_01 + EARNED, CLAIM_03 + EARNED, CLAIM_08 + EARNED,
            "Course total: caught 21 of 46 planted bugs, 3 lesson claims earned.", NOTE, CREDIT);
    private static final String TEXT_B = String.join("\n", CLAIM_01 + EARNED, CLAIM_03 + EARNED, CLAIM_08 + EARNED,
            FINAL_PROJECT_LINE, "Course total: caught 28 of 46 planted bugs, 3 lesson claims earned.", NOTE, CREDIT);

    @TestCase("TEST-CONDITION-API-18")
    @Test
    void aClaimIsEarnedOnlyWhenOneAttemptCaughtEveryBugTheHiddenOneIncluded() {
        ReadModel learner = FixtureLearners.newLearner();
        learner.apply(attempt("rest-assured/01-first-request/exercise-1", Verdict.CAUGHT, Verdict.ESCAPED));
        LessonClaim before = lesson(card(learner), "rest-assured/01-first-request");

        learner.apply(attempt("rest-assured/01-first-request/exercise-1", Verdict.CAUGHT, Verdict.CAUGHT));
        LessonClaim after = lesson(card(learner), "rest-assured/01-first-request");

        assertThat(before.earned()).as("earned with the hidden bug escaped").isFalse();
        assertThat(before.hiddenCaught()).as("hidden caught with the hidden bug escaped").isFalse();
        assertThat(after.earned()).as("earned once one attempt caught all 4 bugs").isTrue();
        assertThat(after.hiddenCaught()).as("hidden caught").isTrue();
    }

    @TestCase("TEST-CONDITION-API-18")
    @Test
    void anAttemptWithoutTheHiddenBugNeverEarnsTheClaim() {
        ReadModel learner = FixtureLearners.newLearner();
        learner.apply(finished("rest-assured/01-first-request/exercise-1", visible(Verdict.CAUGHT, 3)));

        LessonClaim claim = lesson(card(learner), "rest-assured/01-first-request");

        assertThat(claim.earned()).as("earned with 3 of 3 run, when the catalog counts 4 bugs").isFalse();
        assertThat(claim.caught()).as("caught").isEqualTo(3);
        assertThat(claim.total()).as("total, from the catalog").isEqualTo(4);
    }

    @TestCase("TEST-CONDITION-API-18")
    @Test
    void aLaterWeakerAttemptKeepsTheClaimBecauseTheBestAttemptCounts() {
        ReadModel learner = FixtureLearners.newLearner();
        learner.apply(attempt("rest-assured/01-first-request/exercise-1", Verdict.CAUGHT, Verdict.CAUGHT));
        learner.apply(attempt("rest-assured/01-first-request/exercise-1", Verdict.ESCAPED, Verdict.ESCAPED));

        LessonClaim claim = lesson(card(learner), "rest-assured/01-first-request");

        assertThat(claim.earned()).as("earned after a weaker practice run").isTrue();
        assertThat(claim.caught()).as("caught, from the best attempt").isEqualTo(4);
    }

    @TestCase("TEST-CONDITION-API-18")
    @Test
    void theBadAndGoodExampleNeverCountsOnTheCard() {
        ReadModel learner = FixtureLearners.newLearner();
        learner.apply(finished("rest-assured/01-first-request/bad-and-good-example-1", visible(Verdict.CAUGHT, 2)));

        SkillCard card = card(learner);

        assertThat(lesson(card, "rest-assured/01-first-request").caught()).as("caught in lesson 01").isZero();
        assertThat(card.total()).as("course total").isEqualTo(new CourseTotal(0, 46, 0));
    }

    @TestCase("TEST-CONDITION-API-19")
    @Test
    void lessonEightIsEarnedByItsFirstExerciseAloneWhileTheFinalProjectIsOpen() {
        SkillCard card = card(FixtureLearners.learnerA());

        assertThat(lesson(card, "rest-assured/08-maintainable-suites-and-final-project").earned())
                .as("lesson 08 earned by exercise 1").isTrue();
        assertThat(card.finalProject()).as("final project").isEqualTo(new FinalProject(6, 13, false));
        assertThat(card.text()).as("card text").doesNotContain("Final project");
    }

    @TestCase("TEST-CONDITION-API-19")
    @Test
    void theFinalProjectLineAppearsOnlyWhenAllThirteenBugsAreCaught() {
        SkillCard card = card(FixtureLearners.learnerB());

        assertThat(card.finalProject()).as("final project").isEqualTo(new FinalProject(13, 13, true));
        assertThat(card.text().lines()).as("card lines").contains(FINAL_PROJECT_LINE);
    }

    @TestCase("TEST-CONDITION-API-19")
    @Test
    void anUnearnedLessonStaysInTheAnswerAndNeverInTheText() {
        SkillCard card = card(FixtureLearners.learnerA());

        assertThat(card.lessons()).as("one entry per lesson").hasSize(8);
        assertThat(lesson(card, "rest-assured/02-response-bodies").earned()).as("lesson 02 earned").isFalse();
        assertThat(card.text()).as("card text").doesNotContain(CLAIM_02);
    }

    @TestCase("TEST-CONDITION-API-20")
    @Test
    void aCardMadeOnADevProfileSaysSoInItsFirstLine() {
        SkillCard card = SkillCard.from(COURSE, FixtureLearners.learnerA().evidence(), Optional.of("D:\\kalinka-dev"));

        assertThat(card.text().lines().findFirst()).as("first line")
                .contains("DEV PROFILE (development profile): this card was made on a test profile");
        assertThat(card.devProfile()).as("devProfile").contains("D:\\kalinka-dev");
    }

    @TestCase("TEST-CONDITION-API-20")
    @Test
    void aCardOnTheDefaultHomeHasNoDevProfileLine() {
        SkillCard card = card(FixtureLearners.learnerA());

        assertThat(card.text()).as("card text").doesNotContain("DEV PROFILE");
        assertThat(JSON.writeValueAsString(card)).as("card answer").doesNotContain("devProfile");
    }

    @Test
    void learnerAsCardIsTheDocumentedAnswer() {
        String answer = JSON.writeValueAsString(card(FixtureLearners.learnerA()));

        assertThat(JSON.readTree(answer)).as("GET /api/skill-card for learner A")
                .isEqualTo(JSON.readTree(documentedAnswerOfLearnerA()));
    }

    @Test
    void learnerAsCardTextIsTheDocumentedText() {
        assertThat(card(FixtureLearners.learnerA()).text()).isEqualTo(TEXT_A);
    }

    @Test
    void learnerBsCardTextIsTheDocumentedText() {
        assertThat(card(FixtureLearners.learnerB()).text()).isEqualTo(TEXT_B);
    }

    @Test
    void oneEarnedLessonIsCountedInTheSingular() {
        ReadModel learner = FixtureLearners.newLearner();
        learner.apply(attempt("rest-assured/01-first-request/exercise-1", Verdict.CAUGHT, Verdict.CAUGHT));

        assertThat(card(learner).text().lines()).as("card lines")
                .contains("Course total: caught 4 of 46 planted bugs, 1 lesson claim earned.");
    }

    @Test
    void aNewLearnersCardHoldsTheTotalTheNoteAndTheCredit() {
        assertThat(card(FixtureLearners.newLearner()).text()).isEqualTo(String.join("\n",
                "Course total: caught 0 of 46 planted bugs, 0 lesson claims earned.", NOTE, CREDIT));
    }

    private static SkillCard card(ReadModel learner) {
        return SkillCard.from(COURSE, learner.evidence(), Optional.empty());
    }

    private static LessonClaim lesson(SkillCard card, String lesson) {
        return card.lessons().stream().filter(claim -> claim.lesson().equals(lesson)).findFirst()
                .orElseThrow(() -> new AssertionError("no lesson " + lesson + " on the card"));
    }

    private static String documentedAnswerOfLearnerA() {
        return """
                {"credit":"Kalinka, by Stoyan Topchiyski",
                 "lessons":[
                  {"lesson":"rest-assured/01-first-request",
                   "title":"The status code that lies","claim":"%s",
                   "caught":4,"total":4,"hiddenCaught":true,"earned":true},
                  {"lesson":"rest-assured/02-response-bodies",
                   "title":"Right shape, wrong data","claim":"%s",
                   "caught":3,"total":4,"hiddenCaught":false,"earned":false},
                  {"lesson":"rest-assured/03-collections-and-pagination",
                   "title":"Lists that lose, repeat or miscount","claim":"%s",
                   "caught":4,"total":4,"hiddenCaught":true,"earned":true},
                  {"lesson":"rest-assured/04-creating-resources",
                   "title":"Saved, or only said so","claim":"%s",
                   "caught":0,"total":4,"hiddenCaught":false,"earned":false},
                  {"lesson":"rest-assured/05-negative-and-boundary-tests",
                   "title":"Wrong at the edge of a rule","claim":"%s",
                   "caught":0,"total":4,"hiddenCaught":false,"earned":false},
                  {"lesson":"rest-assured/06-updates-deletes-and-isolation",
                   "title":"Changed too much, too little, or the wrong thing","claim":"%s",
                   "caught":0,"total":5,"hiddenCaught":false,"earned":false},
                  {"lesson":"rest-assured/07-authentication-and-authorization",
                   "title":"The wrong person got in","claim":"%s",
                   "caught":0,"total":4,"hiddenCaught":false,"earned":false},
                  {"lesson":"rest-assured/08-maintainable-suites-and-final-project",
                   "title":"The contract that drifted, and the final project","claim":"%s",
                   "caught":4,"total":4,"hiddenCaught":true,"earned":true}],
                 "finalProject":{"caught":6,"total":13,"earned":false},
                 "total":{"caught":21,"total":46,"lessonsEarned":3},
                 "text":"%s"}
                """.formatted(Stream.of(CLAIM_01, CLAIM_02, CLAIM_03, CLAIM_04, CLAIM_05, CLAIM_06, CLAIM_07,
                        CLAIM_08, TEXT_A).map(SkillCardTest::jsonString).toArray());
    }

    private static String jsonString(String text) {
        return text.replace("\"", "\\\"").replace("\n", "\\n");
    }
}

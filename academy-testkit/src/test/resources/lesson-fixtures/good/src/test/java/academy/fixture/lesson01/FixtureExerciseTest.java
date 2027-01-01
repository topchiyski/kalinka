// Fixture for the lesson linter: never compiled.
package academy.fixture.lesson01;

class FixtureExerciseTest {

    @Test
    @GradedAgainstBugs
    @Lesson("fixture/01-fixture-lesson/exercise-1")
    void unknownBookReturns404(RequestSpecification systemUnderTest) {
        // Prediction for lesson 01: before you write the test, name three ways the answer
        // could be wrong and still look fine.
        // 1.
        // 2.
        // 3.

        // TODO: send GET /books/9999 and check the status. (fixture: the lesson linter reads this line)
        fail("Not written yet: write the test for lesson 01, exercise 1 (fixture/01-fixture-lesson/exercise-1)");
    }
}

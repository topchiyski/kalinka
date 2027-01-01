// Fixture for the lesson linter: never compiled.
package academy.fixture.lesson01;

class FixtureDiagnosisTest {

    @Test
    @GradedAgainstBugs(of = "fixture/01-fixture-lesson/exercise-1")
    @Lesson("fixture/01-fixture-lesson/red-test-1")
    void anExpiredTokenIsTurnedAway(RequestSpecification systemUnderTest) {
        given().spec(systemUnderTest).when().get("/books/9999").then().statusCode(200);
    }
}

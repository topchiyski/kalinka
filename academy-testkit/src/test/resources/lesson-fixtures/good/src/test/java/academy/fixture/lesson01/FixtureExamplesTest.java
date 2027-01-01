// Fixture for the lesson linter: never compiled.
package academy.fixture.lesson01;

class FixtureExamplesTest {

    @Test
    @Lesson("fixture/01-fixture-lesson/example-1")
    void existingBookReturns200(RequestSpecification systemUnderTest) {
        given().spec(systemUnderTest).when().get("/books/1").then().statusCode(200);
    }

    @Test
    @GradedAgainstBugs
    @BadExample
    @Lesson("fixture/01-fixture-lesson/bad-and-good-example-1")
    void bad_responseIsNotNull(RequestSpecification systemUnderTest) {
        assertNotNull(given().spec(systemUnderTest).when().get("/books/1"));
    }

    @Test
    @GradedAgainstBugs
    @Lesson("fixture/01-fixture-lesson/bad-and-good-example-1")
    void good_okAndJson(RequestSpecification systemUnderTest) {
        given().spec(systemUnderTest).when().get("/books/1").then().statusCode(200).contentType(ContentType.JSON);
    }
}

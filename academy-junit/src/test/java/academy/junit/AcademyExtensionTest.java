package academy.junit;

import academy.junit.fixtures.FixtureLessons;
import academy.junit.fixtures.SpecFixtures;
import academy.junit.spi.CurrentBug;
import academy.junit.spi.ServerUrl;
import academy.testkit.TestCase;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.platform.engine.TestExecutionResult;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AcademyExtension and the injected systemUnderTest specs (FUNCTIONAL-REQUIREMENT-11, FUNCTIONAL-REQUIREMENT-12)
 * against a JDK HttpServer stub. These tests use {@code @ExtendWith(AcademyExtension.class)} directly, not
 * {@code @Lesson}, so the auto-registered listener writes nothing during this build.
 */
class AcademyExtensionTest {

    StubServer server;
    String previousUrl;

    @BeforeEach
    void startStub() {
        server = StubServer.start();
        previousUrl = System.getProperty(ServerUrl.PROPERTY);
        System.setProperty(ServerUrl.PROPERTY, server.url());
    }

    @AfterEach
    void stopStub() {
        CurrentBug.clear();
        if (previousUrl == null) {
            System.clearProperty(ServerUrl.PROPERTY);
        } else {
            System.setProperty(ServerUrl.PROPERTY, previousUrl);
        }
        server.close();
    }

    StubServer.Request onlyBooksRequest() {
        assertThat(server.requestsTo("/shelf/books/1")).hasSize(1);
        return server.requestsTo("/shelf/books/1").getFirst();
    }

    /** A clock the test moves by hand. */
    private static final class MovableClock extends Clock {
        Instant now = Instant.parse("2026-11-16T10:00:00Z");

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    @ExtendWith(AcademyExtension.class)
    void theSpecUsesTheServerUrlBasePathShelfAndJson(RequestSpecification systemUnderTest) {
        given().spec(systemUnderTest).when().get("/books/1").then().statusCode(200);

        StubServer.Request request = onlyBooksRequest();
        assertThat(request.header("Content-Type")).get().asString().startsWith("application/json");
        assertThat(request.header("Host")).contains(server.url().substring("http://".length()));
    }

    @Test
    @ExtendWith(AcademyExtension.class)
    void theAdminTokenIsFetchedOnceOnTheFirstRequestAndReused(RequestSpecification systemUnderTest) {
        assertThat(server.requests()).as("no request before the test sends one").isEmpty();

        given().spec(systemUnderTest).get("/books/1");
        given().spec(systemUnderTest).get("/books/2");

        assertThat(server.requestsTo("/shelf/auth/token")).singleElement().satisfies(token -> {
            assertThat(token.method()).isEqualTo("POST");
            assertThat(token.body()).isEqualTo("{\"username\":\"admin\",\"password\":\"admin-pass\"}");
            assertThat(token.header("Content-Type")).contains("application/json");
        });
        assertThat(server.requestsTo("/shelf/books/1").getFirst().header("Authorization")).contains("Bearer token-1");
        assertThat(server.requestsTo("/shelf/books/2").getFirst().header("Authorization")).contains("Bearer token-1");
    }

    @Test
    @ExtendWith(AcademyExtension.class)
    void aTestThatSendsNothingNeverContactsTheServer(RequestSpecification systemUnderTest) {
        assertThat(systemUnderTest).isNotNull();
        assertThat(server.requests()).isEmpty();
    }

    @Test
    @ExtendWith(AcademyExtension.class)
    void anAnonymousSpecSendsNoAuthorizationAndFetchesNoToken(@Anonymous RequestSpecification anonymous) {
        given().spec(anonymous).get("/books/1");

        assertThat(onlyBooksRequest().header("Authorization")).isEmpty();
        assertThat(onlyBooksRequest().header("Content-Type")).get().asString().startsWith("application/json");
        assertThat(server.requestsTo("/shelf/auth/token")).isEmpty();
    }

    @Test
    void aLessonTestWithAnAnonymousSpecPasses() {
        NestedLauncher.Finished run = runTheAnonymousLessonTest();

        assertThat(run.status()).as("the @Anonymous lesson test ended with %s", run.throwable())
                .isEqualTo(TestExecutionResult.Status.SUCCESSFUL);
    }

    @Test
    void anAnonymousRequestInALessonTestCarriesNoAuthorizationHeader() {
        runTheAnonymousLessonTest();

        assertThat(server.requestsTo("/shelf/books/1"))
                .as("requests to /shelf/books/1 from an @Anonymous spec in a @Lesson test")
                .singleElement()
                .satisfies(request -> assertThat(request.header("Authorization"))
                        .as("the Authorization header of an @Anonymous request in a @Lesson test").isEmpty());
    }

    @Test
    void anAnonymousSpecInALessonTestFetchesNoToken() {
        runTheAnonymousLessonTest();

        assertThat(server.requestsTo("/shelf/auth/token"))
                .as("token requests for an @Anonymous spec in a @Lesson test").isEmpty();
    }

    private NestedLauncher.Finished runTheAnonymousLessonTest() {
        return NestedLauncher.runWithoutListener(SpecFixtures.AnonymousInALesson.class).only();
    }

    @Test
    @ExtendWith(AcademyExtension.class)
    void anAuthorizationHeaderTheLearnerSetsWins(RequestSpecification systemUnderTest) {
        given().spec(systemUnderTest).header("Authorization", "Bearer mine").get("/books/1");

        assertThat(onlyBooksRequest().header("Authorization")).contains("Bearer mine");
        assertThat(server.requestsTo("/shelf/auth/token")).isEmpty();
    }

    @Test
    @ExtendWith(AcademyExtension.class)
    void noBugHeaderWhileTheHolderIsEmpty(RequestSpecification systemUnderTest,
                                              @Anonymous RequestSpecification anonymous) {
        given().spec(systemUnderTest).get("/books/1");
        given().spec(anonymous).get("/books/2");

        assertThat(server.requests()).allSatisfy(request -> assertThat(request.header(CurrentBug.HEADER)).isEmpty());
    }

    @Test
    @ExtendWith(AcademyExtension.class)
    void theBugHeaderIsSentWhileTheHolderIsSetOnBothSpecs(RequestSpecification systemUnderTest,
                                                              @Anonymous RequestSpecification anonymous) {
        CurrentBug.set("bug-404-returns-200");

        given().spec(systemUnderTest).get("/books/1");
        given().spec(anonymous).get("/books/2");

        assertThat(server.requestsTo("/shelf/books/1").getFirst().header(CurrentBug.HEADER)).contains("bug-404-returns-200");
        assertThat(server.requestsTo("/shelf/books/2").getFirst().header(CurrentBug.HEADER)).contains("bug-404-returns-200");
    }

    @Test
    @ExtendWith(AcademyExtension.class)
    void aSpecBuiltBeforeTheHolderIsSetStillSendsTheHeader(RequestSpecification systemUnderTest) {
        RequestSpecification reused = given().spec(systemUnderTest);

        given().spec(reused).get("/books/1");
        CurrentBug.set("bug-pagination-off-by-one");
        given().spec(reused).get("/books/2");
        CurrentBug.clear();
        given().spec(reused).get("/books/3");

        assertThat(server.requestsTo("/shelf/books/1").getFirst().header(CurrentBug.HEADER)).isEmpty();
        assertThat(server.requestsTo("/shelf/books/2").getFirst().header(CurrentBug.HEADER)).contains("bug-pagination-off-by-one");
        assertThat(server.requestsTo("/shelf/books/3").getFirst().header(CurrentBug.HEADER)).isEmpty();
    }

    @Test
    void theTokenIsFetchedAgainThirtySecondsBeforeItExpires() {
        server.expiresIn(3600);
        MovableClock clock = new MovableClock();
        TokenCache cache = new TokenCache(clock, new HttpFetcher());
        RequestSpecification systemUnderTest = ShelfSpecifications.admin(ServerUrl.parse(server.url()), cache);

        given().spec(systemUnderTest).get("/books/1");
        clock.now = clock.now.plus(Duration.ofSeconds(3600 - 31));
        given().spec(systemUnderTest).get("/books/2");
        clock.now = clock.now.plus(Duration.ofSeconds(1));
        given().spec(systemUnderTest).get("/books/3");
        given().spec(systemUnderTest).get("/books/4");

        assertThat(server.requestsTo("/shelf/auth/token")).hasSize(2);
        assertThat(server.requestsTo("/shelf/books/2").getFirst().header("Authorization")).contains("Bearer token-1");
        assertThat(server.requestsTo("/shelf/books/3").getFirst().header("Authorization")).contains("Bearer token-2");
        assertThat(server.requestsTo("/shelf/books/4").getFirst().header("Authorization")).contains("Bearer token-2");
    }

    @Test
    void tokensAreCachedPerBaseUri() {
        MovableClock clock = new MovableClock();
        TokenCache cache = new TokenCache(clock, new HttpFetcher());
        try (StubServer other = StubServer.start()) {
            given().spec(ShelfSpecifications.admin(ServerUrl.parse(server.url()), cache)).get("/books/1");
            given().spec(ShelfSpecifications.admin(ServerUrl.parse(other.url()), cache)).get("/books/1");
            given().spec(ShelfSpecifications.admin(ServerUrl.parse(server.url()), cache)).get("/books/1");

            assertThat(server.requestsTo("/shelf/auth/token")).hasSize(1);
            assertThat(other.requestsTo("/shelf/auth/token")).hasSize(1);
        }
    }

    @Test
    void aNonLoopbackServerUrlFailsTheParameterResolutionWithAClearMessage() {
        System.setProperty(ServerUrl.PROPERTY, "http://example.com:8080");

        NestedLauncher.Finished run = NestedLauncher.runWithoutListener(SpecFixtures.NeedsSpec.class).only();

        assertThat(run.status()).isEqualTo(TestExecutionResult.Status.FAILED);
        assertThat(run.throwable()).get().isInstanceOf(ParameterResolutionException.class)
                .extracting(Throwable::getMessage).asString()
                .contains("http://example.com:8080")
                .contains("localhost or 127.0.0.1")
                .contains("stay on this machine");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-16")
    void aMalformedItemIdFailsTheTestBeforeItRunsAndNamesTheIdAndTheFormat() {
        FixtureLessons.MalformedId.bodyRan = false;

        NestedLauncher.Finished run = NestedLauncher.runWithoutListener(FixtureLessons.MalformedId.class).only();

        assertThat(run.status()).isEqualTo(TestExecutionResult.Status.FAILED);
        assertThat(run.throwable()).get().extracting(Throwable::getMessage).asString()
                .contains("rest-assured/3/example")
                .contains("<course>/<lesson number>-<lesson>/<kind>-<n>")
                .contains("theory, example, bad-and-good-example, common-mistake, exercise, solution, takeaway,"
                        + " real-incident, prediction, red-test");
        assertThat(FixtureLessons.MalformedId.bodyRan).isFalse();
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-16")
    void aRealIncidentAPredictionAndARedTestAreValidItems() {
        LaunchOutcome ide = NestedLauncher.runWithoutListener(FixtureLessons.NewerItemTypes.class);

        assertThat(ide.tests).hasSize(3).allSatisfy(test -> assertThat(test.status())
                .as("%s ended with %s", test.displayName(), test.throwable())
                .isEqualTo(TestExecutionResult.Status.SUCCESSFUL));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8080", "http://127.0.0.1:8080", "http://LOCALHOST:9000/", "https://localhost"})
    void loopbackServerUrlsAreAccepted(String url) {
        assertThat(ServerUrl.parse(url).base()).startsWith("http").doesNotEndWith("/");
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://example.com:8080", "http://10.0.0.5:8080", "http://127.0.0.1.evil.example:8080",
        "http://[::1]:8080",
        "http://localhost.evil.example", "ftp://localhost", "http://localhost:8080/api", "localhost:8080", " "})
    void otherServerUrlsAreRejected(String url) {
        assertThatThrownBy(() -> ServerUrl.parse(url)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("academy.server.url");
    }

    @Test
    void theOriginIsSchemeHostAndPort() {
        assertThat(ServerUrl.parse("http://localhost:8080/").origin()).isEqualTo("http://localhost:8080");
        assertThat(ServerUrl.parse("http://127.0.0.1:9").origin()).isEqualTo("http://127.0.0.1:9");
    }
}

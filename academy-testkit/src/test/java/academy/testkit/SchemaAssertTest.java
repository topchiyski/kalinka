package academy.testkit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** SchemaAssert against contracts/event-v1.schema.json, with lines from EventBuilder and the golden fixtures. */
class SchemaAssertTest {

    static Stream<EventBuilder> oneValidEventPerType() {
        return Stream.of(
                EventBuilder.testFinished("rest-assured/03-collections-and-pagination/exercise-2")
                        .bug("bug-a", "CAUGHT", false, null)
                        .bug("bug-b", "ESCAPED", false, "Check the status code")
                        .bug("bug-c", "ERRORED", true, null),
                EventBuilder.lessonViewed("rest-assured/03-collections-and-pagination/theory-1"),
                EventBuilder.planSet(),
                EventBuilder.progressReset());
    }

    @ParameterizedTest
    @MethodSource("oneValidEventPerType")
    void aValidEventOfEachTypePasses(EventBuilder event) {
        assertThatCode(() -> SchemaAssert.assertValidEvent(event.json())).doesNotThrowAnyException();
        assertThat(SchemaAssert.eventErrors(event.json())).isEmpty();
    }

    @Test
    void aTestFinishedWithAnErrorMessagePasses() {
        SchemaAssert.assertValidEvent(EventBuilder.testFinished("rest-assured/01-first-request/exercise-1")
                .with("status", "FAILED").error("expected 200 but was 404").json());
    }

    @Test
    void aHiddenBugWithAHintFails() {
        String json = EventBuilder.testFinished("rest-assured/03-collections-and-pagination/exercise-2")
                .bug("bug-x", "ESCAPED", true, "a hint").json();

        assertThat(SchemaAssert.eventErrors(json)).isNotEmpty();
        assertThatThrownBy(() -> SchemaAssert.assertValidEvent(json)).isInstanceOf(AssertionError.class)
                .hasMessageContaining("event-v1.schema.json");
    }

    @Test
    void aMissingIdFails() {
        SchemaAssert.assertInvalidEvent(EventBuilder.lessonViewed("rest-assured/03-collections-and-pagination/theory-1")
                .without("id").json());
    }

    @Test
    void anUnknownVerdictFails() {
        SchemaAssert.assertInvalidEvent(
                EventBuilder.testFinished("rest-assured/03-collections-and-pagination/exercise-2")
                        .bug("bug-x", "MISSED", false, null).json());
    }

    @Test
    void anUnknownTypeAndAVersionTwoEventFail() {
        SchemaAssert.assertInvalidEvent(EventBuilder.ofType("badge.awarded").json());
        SchemaAssert.assertInvalidEvent(EventBuilder.planSet().version(2).json());
    }

    @Test
    void aTimestampWithoutMillisecondsFails() {
        SchemaAssert.assertInvalidEvent(EventBuilder.planSet().with("ts", "2026-11-16T10:15:02Z").json());
    }

    @Test
    void assertInvalidEventFailsOnAValidEvent() {
        assertThatThrownBy(() -> SchemaAssert.assertInvalidEvent(EventBuilder.planSet().json()))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void extraFieldsAreAllowed() {
        SchemaAssert.assertValidEvent(EventBuilder.planSet().with("futureField", "x").json());
    }

    @Test
    void everyEventLineOfTheAllTypesFixtureIsValidAndTheHeaderIsNot() throws IOException {
        List<String> lines = fixture("v1-all-types.jsonl");

        assertThat(lines).hasSize(6);
        assertThat(lines.getFirst()).isEqualTo(
                "{\"v\":1,\"type\":\"fixture.header\",\"fixture\":\"v1-all-types.jsonl\",\"note\":\"test data, not learner data\"}");
        SchemaAssert.assertInvalidEvent(lines.getFirst());
        lines.subList(1, lines.size()).forEach(SchemaAssert::assertValidEvent);
    }

    @Test
    void theDamagedFixtureStartsWithItsHeaderAndEndsWithoutALineEnd() throws IOException {
        String text = new String(resource("v1-damaged.jsonl"), StandardCharsets.UTF_8);

        assertThat(text).startsWith(
                "{\"v\":1,\"type\":\"fixture.header\",\"fixture\":\"v1-damaged.jsonl\",\"note\":\"test data, not learner data\"}\n");
        assertThat(text).doesNotEndWith("\n");
    }

    static List<String> fixture(String name) throws IOException {
        return new String(resource(name), StandardCharsets.UTF_8).lines().toList();
    }

    static byte[] resource(String name) throws IOException {
        try (InputStream in = SchemaAssertTest.class.getResourceAsStream("/fixtures/logs/" + name)) {
            assertThat(in).as("fixture %s on the classpath", name).isNotNull();
            return in.readAllBytes();
        }
    }
}

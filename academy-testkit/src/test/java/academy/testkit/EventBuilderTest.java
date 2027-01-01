package academy.testkit;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EventBuilderTest {

    @Test
    void testFinishedStartsWithTheFieldsOfTheTechnicalDesignExample() {
        String json = EventBuilder.testFinished("rest-assured/03-collections-and-pagination/exercise-2")
                .id("e-1").json();

        assertThat(json).isEqualTo("{\"v\":1,\"id\":\"e-1\",\"ts\":\"2026-11-16T10:15:02.123Z\",\"type\":\"test.finished\","
                + "\"source\":\"ide\",\"session\":\"test-session\","
                + "\"item\":\"rest-assured/03-collections-and-pagination/exercise-2\",\"status\":\"PASSED\","
                + "\"durationMs\":412,\"bugs\":[],\"error\":null}");
    }

    @Test
    void bugLeavesOutANullHint() {
        String json = EventBuilder.testFinished("x").bug("bug-a", "CAUGHT", true, null)
                .bug("bug-b", "ESCAPED", false, "hint b").json();

        assertThat(json).contains("{\"id\":\"bug-a\",\"verdict\":\"CAUGHT\",\"hidden\":true}")
                .contains("{\"id\":\"bug-b\",\"verdict\":\"ESCAPED\",\"hidden\":false,\"hint\":\"hint b\"}");
    }

    @Test
    void toStringIsTheJsonLine() {
        EventBuilder plan = EventBuilder.planSet();

        assertThat(plan).hasToString(plan.json());
    }

    @Test
    void eachBuilderGetsANewId() {
        assertThat(EventBuilder.planSet().id()).isNotEqualTo(EventBuilder.planSet().id());
    }

    @Test
    void withoutAndWithChangeFields() {
        String json = EventBuilder.lessonViewed("a").without("session").with("item", "b")
                .with(node -> node.put("extra", 7)).json();

        assertThat(json).doesNotContain("session").contains("\"item\":\"b\"").contains("\"extra\":7");
    }

    @Test
    void bugOnATypeWithoutBugsCreatesTheArray() {
        assertThat(EventBuilder.ofType("custom").bug("v", "CAUGHT", false, null).json())
                .contains("\"bugs\":[{\"id\":\"v\"");
    }
}

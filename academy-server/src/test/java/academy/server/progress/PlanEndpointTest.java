package academy.server.progress;

import academy.core.event.Event;
import academy.core.event.PlanSet;
import academy.core.event.Rhythm;
import academy.core.log.EventLogReader;
import academy.server.Await;
import academy.server.Learner;
import academy.server.SseClient;
import academy.server.ingest.Ingestor;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code POST /api/plan} stores the weekly rhythm in the event log, or refuses bad input with a plain message. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PlanEndpointTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Duration WAIT = Duration.ofSeconds(10);
    private static final String VALID_PLAN =
            "{\"days\":[\"TUESDAY\",\"THURSDAY\"],\"time\":\"08:30\",\"zone\":\"Europe/Sofia\"}";
    private static final Map<String, String> REFUSALS = Map.of(
            "{\"days\":[\"FUNDAY\"],\"zone\":\"Europe/Sofia\"}",
            "\"FUNDAY\" is not a day name. Use MONDAY to SUNDAY.",
            "{\"days\":[\"MONDAY\",\"MONDAY\"],\"zone\":\"Europe/Sofia\"}",
            "MONDAY is listed twice. List each day once.",
            "{\"days\":[\"MONDAY\"],\"time\":\"8:30\",\"zone\":\"Europe/Sofia\"}",
            "\"8:30\" is not a time. Use HH:mm, for example 08:30.",
            "{\"days\":[\"MONDAY\"],\"zone\":\"Mars/Olympus\"}",
            "\"Mars/Olympus\" is not a time zone Kalinka knows. Use a name such as Europe/Sofia.",
            "{\"days\":[\"MONDAY\"],\"zone\":\"+02:00\"}",
            "\"+02:00\" is not a time zone Kalinka knows. Use a name such as Europe/Sofia.",
            "{\"days\":[\"MONDAY\"]}",
            "The plan needs \"days\" (a list, possibly empty) and \"zone\".",
            "{\"zone\":\"Europe/Sofia\"}",
            "The plan needs \"days\" (a list, possibly empty) and \"zone\".");

    @TempDir
    static Path home;

    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    @Autowired
    Ingestor ingestor;

    @TestCase("TEST-CONDITION-API-17")
    @Test
    void aValidPlanIsAnsweredWithNoContent() {
        HttpResponse<String> answer = Learner.post(port, "/api/plan", VALID_PLAN);

        assertThat(answer.statusCode()).as("plan answer " + answer.body()).isEqualTo(204);
    }

    @TestCase("TEST-CONDITION-API-17")
    @Test
    void aValidPlanIsShownInTheProgressAnswer() {
        Learner.post(port, "/api/plan", VALID_PLAN);
        Await.until(WAIT, () -> ingestor.progress().plan().map(PlanView::days)
                .equals(Optional.of(List.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY))), "the plan is ingested");

        JsonNode plan = JSON.readTree(Learner.get(port, "/api/progress")).get("plan");

        assertThat(plan.toString()).as("the plan in GET /api/progress")
                .startsWith("{\"days\":[\"TUESDAY\",\"THURSDAY\"],\"time\":\"08:30\",\"zone\":\"Europe/Sofia\",");
    }

    @TestCase("TEST-CONDITION-API-17")
    @Test
    void aValidPlanTellsTheStreamToFetchAgain() {
        try (SseClient client = SseClient.connect(port, null)) {
            Learner.post(port, "/api/plan", VALID_PLAN);

            assertThat(client.next(WAIT).name()).as("stream event after the plan").isEqualTo("resync");
        }
    }

    @TestCase("TEST-CONDITION-API-17")
    @Test
    void anEmptyListOfDaysWithoutAZoneClearsThePlan() {
        Learner.post(port, "/api/plan", "{\"days\":[\"MONDAY\"],\"zone\":\"Europe/Sofia\"}");
        Await.until(WAIT, () -> ingestor.progress().plan().isPresent(), "the plan is shown");

        HttpResponse<String> answer = Learner.post(port, "/api/plan", "{\"days\":[]}");

        assertThat(answer.statusCode()).as("plan answer " + answer.body()).isEqualTo(204);
        Await.until(WAIT, () -> ingestor.progress().plan().isEmpty(), "the plan is cleared");
    }

    @TestCase("TEST-CONDITION-API-17")
    @ParameterizedTest
    @ValueSource(strings = {"Z", "+02:00", "UTC+2"})
    void aZoneOffsetIsRefusedRatherThanStoredAsAPlanTheLogCannotReadBack(String offset) {
        HttpResponse<String> answer = Learner.post(port, "/api/plan",
                "{\"days\":[\"MONDAY\"],\"zone\":\"" + offset + "\"}");

        assertThat(answer.statusCode()).as("answer to the zone " + offset + ": " + answer.body()).isEqualTo(400);
        assertThat(JSON.readTree(answer.body()).get("message").stringValue()).as("message for the zone " + offset)
                .isEqualTo("\"" + offset + "\" is not a time zone Kalinka knows. Use a name such as Europe/Sofia.");
    }

    @TestCase("TEST-CONDITION-API-17")
    @Test
    void aPlanWithARegionZoneIsReadBackFromTheLogAsItWasPosted() {
        Learner.post(port, "/api/plan", "{\"days\":[\"MONDAY\"],\"time\":\"07:15\",\"zone\":\"America/New_York\"}");

        Event last = new EventLogReader(home, warning -> { }).readAll().getLast();

        assertThat(last).as("the last line of the event log").isInstanceOf(PlanSet.class);
        assertThat(((PlanSet) last).plan()).as("the plan read back from the log").isEqualTo(new Rhythm(
                List.of(DayOfWeek.MONDAY), Optional.of(LocalTime.of(7, 15)), ZoneId.of("America/New_York")));
    }

    @TestCase("TEST-CONDITION-API-17")
    @Test
    void badInputIsRefusedWithAPlainMessage() {
        for (Map.Entry<String, String> refusal : REFUSALS.entrySet()) {
            HttpResponse<String> answer = Learner.post(port, "/api/plan", refusal.getKey());

            assertThat(answer.statusCode()).as("answer to " + refusal.getKey()).isEqualTo(400);
            assertThat(JSON.readTree(answer.body()).get("message").stringValue()).as("message for " + refusal.getKey())
                    .isEqualTo(refusal.getValue());
        }
    }

    @TestCase("TEST-CONDITION-API-17")
    @Test
    void badInputWritesNothing() throws IOException {
        byte[] logBefore = logBytes();

        REFUSALS.keySet().forEach(body -> Learner.post(port, "/api/plan", body));

        assertThat(logBytes()).as("the event log after every refused plan").isEqualTo(logBefore);
    }

    private static byte[] logBytes() throws IOException {
        Path log = home.resolve("events.jsonl");
        return Files.exists(log) ? Files.readAllBytes(log) : new byte[0];
    }
}

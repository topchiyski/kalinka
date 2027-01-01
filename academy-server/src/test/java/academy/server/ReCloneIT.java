package academy.server;

import academy.core.event.BugResult;
import academy.core.event.Verdict;
import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Progress lives in the academy home, never in the clone, so a fresh clone on the same home shows the same progress
 * and the same skill card (TEST-CONDITION-API-22).
 */
class ReCloneIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Path LESSONS = Path.of("courses", "api-rest-assured", "lessons");

    @TestCase("TEST-CONDITION-API-22")
    @Test
    void aSecondCloneOnTheSameHomeAnswersTheSameProgressAndTheSameCard(@TempDir Path home, @TempDir Path firstClone,
                                                                        @TempDir Path secondClone) throws IOException {
        copyTheCourse(firstClone);
        copyTheCourse(secondClone);
        Learner learner = new Learner(home);
        learner.append(Learner.finished("rest-assured/01-first-request/exercise-1", "FAILED", Learner.caught("v1"),
                Learner.caught("v2"), Learner.caught("v3"), hiddenCaught("h1")));
        learner.append(Learner.finished("rest-assured/02-response-bodies/exercise-1", "FAILED", Learner.caught("v1"),
                Learner.escaped("v2", "Check the price")));

        List<JsonNode> fromTheFirstClone = answers(home, firstClone);
        List<JsonNode> fromTheSecondClone = answers(home, secondClone);

        assertThat(fromTheSecondClone).as("GET /api/progress and GET /api/skill-card from the second clone")
                .isEqualTo(fromTheFirstClone);
        assertThat(fromTheFirstClone.getFirst().get("counts").get("events").longValue()).as("events in the progress")
                .isEqualTo(2);
        assertThat(fromTheFirstClone.getLast().get("total").get("lessonsEarned").intValue()).as("claims on the card")
                .isEqualTo(1);
    }

    private static List<JsonNode> answers(Path home, Path clone) {
        try (ConfigurableApplicationContext server = Servers.start(home, "--academy.repository=" + clone)) {
            int port = Servers.port(server);
            return List.of(JSON.readTree(Learner.get(port, "/api/progress")),
                    JSON.readTree(Learner.get(port, "/api/skill-card")));
        }
    }

    private static void copyTheCourse(Path clone) throws IOException {
        Files.createDirectories(clone.resolve(".mvn"));
        Path lessons = Files.createDirectories(clone.resolve(LESSONS));
        try (DirectoryStream<Path> files = Files.newDirectoryStream(RepoRoot.find().resolve(LESSONS), "*.md")) {
            for (Path file : files) {
                Files.copy(file, lessons.resolve(file.getFileName().toString()));
            }
        }
    }

    private static BugResult hiddenCaught(String id) {
        return new BugResult(id, Verdict.CAUGHT, true, null, null);
    }
}

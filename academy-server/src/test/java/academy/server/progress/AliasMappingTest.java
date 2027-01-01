package academy.server.progress;

import academy.core.event.Envelope;
import academy.core.event.Event;
import academy.core.event.TestFinished;
import academy.core.event.BugResult;
import academy.core.event.Verdict;
import academy.server.catalog.LessonCatalog;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * After a pull renames a lesson item, results recorded under its old ID count for the new one
 * (TEST-CONDITION-API-10).
 */
class AliasMappingTest {

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    private static final String OLD_ID = "demo/01-demo-lesson/exercise-0";
    private static final String NEW_ID = "demo/01-demo-lesson/exercise-1";

    @TestCase("TEST-CONDITION-API-10")
    @Test
    void anEventWithAnOldItemIdIsCreditedToTheItemThatListsItAsAnAlias(@TempDir Path repository) throws IOException {
        ReadModel model = new ReadModel(renamedLesson(repository), warning -> { });
        model.apply(finished(OLD_ID, new BugResult("v1", Verdict.ESCAPED, false, null, null)));
        model.apply(finished(NEW_ID, new BugResult("v1", Verdict.CAUGHT, false, null, null)));

        ProgressView view = model.view(NOW, Optional.empty());

        assertThat(view.items()).extracting(ItemSummary::item).as("items").containsExactly(NEW_ID);
        ItemSummary renamed = view.items().getFirst();
        assertThat(renamed.attempts()).as("attempts under the old and the new ID").isEqualTo(2);
        assertThat(renamed.firstAttempt()).as("the first attempt, made under the old ID").isEqualTo(new Catch(0, 1));
        assertThat(view.courses().getFirst().itemsComplete()).as("complete items of the course").isEqualTo(1);
    }

    private static LessonCatalog renamedLesson(Path repository) throws IOException {
        Files.createDirectories(repository.resolve(".mvn"));
        Path lessons = Files.createDirectories(repository.resolve("courses").resolve("demo").resolve("lessons"));
        Files.writeString(lessons.resolve("01-renamed.md"), """
                ---
                id: demo/01-demo-lesson
                course: demo
                order: 1
                title: Renamed
                claim: I can do it.
                items:
                  - id: demo/01-demo-lesson/exercise-1
                    type: exercise
                    aliases: [demo/01-demo-lesson/exercise-0]
                    visibleBugs: 1
                ---
                """);
        return LessonCatalog.read(repository, warning -> { });
    }

    private static TestFinished finished(String item, BugResult... bugs) {
        return new TestFinished(new Envelope(Event.VERSION, Event.newId(), NOW, "ide", "test-session"), item, "PASSED",
                100, List.of(bugs), null);
    }
}

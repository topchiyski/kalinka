package academy.server.page;

import academy.server.ide.OpenAnswer;
import academy.server.page.OpenOutcomeModel.Failure;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Works out what a lesson page adds after a press on Open in IDE, from the server's answer and the place the exercise
 * locator found.
 */
final class OpenOutcomeModelBuilder {

    private static final String OPENED = "opened";
    private static final String STARTING = "starting";
    private static final String STARTING_WORDS = "open.starting.";
    private static final String UNKNOWN_IDE = "unknown";
    // The page's own list: a reason the server gives later and the page does not know shows the fallback sentence.
    private static final Set<String> REASONS = Set.of("not-a-course", "outside-course", "no-such-file",
            "not-allowed-type", "line-out-of-range", "no-ide-found", "busy", "launch-error", "exit-code");
    private static final String REASON_WORDS = "open.reason.";
    private static final String UNKNOWN_REASON = "unknown";
    private static final String NO_PLACE_WORDS = "open.no-place";
    private static final List<String> IDES = List.of("intellij", "vscode");
    private static final String KEYS_WORDS = "open.keys.";
    private static final String ON_A_MAC = ".mac";

    private OpenOutcomeModelBuilder() {
    }

    /** What the page adds after {@code answer} to a request to open {@code place} on the computer {@code system}. */
    static OpenOutcomeModel build(OpenAnswer answer, ExercisePlace place, SystemName system) {
        if (answer.result().equals(OPENED)) {
            return new OpenOutcomeModel(Optional.empty(), Optional.empty());
        }
        if (answer.result().equals(STARTING)) {
            return new OpenOutcomeModel(Optional.empty(), Optional.of(startingWords(answer.ide())));
        }
        String reason = answer.reason().filter(REASONS::contains).orElse(UNKNOWN_REASON);
        Optional<String> keys = IDES.stream().filter(answer.ide()::equals).map(ide -> keysWords(ide, system))
                .findFirst();
        return new OpenOutcomeModel(
                Optional.of(new Failure(REASON_WORDS + reason, Optional.of(copyLine(answer, place)), keys)),
                Optional.empty());
    }

    /** What the page adds when no single test file was found for the exercise, so nothing was asked to open. */
    static OpenOutcomeModel noPlace() {
        return new OpenOutcomeModel(Optional.of(new Failure(NO_PLACE_WORDS, Optional.empty(), Optional.empty())),
                Optional.empty());
    }

    /** The keys of both IDEs' Go to File words in messages.properties, for the computer {@code system}. */
    static List<String> goToFileKeys(SystemName system) {
        return IDES.stream().map(ide -> keysWords(ide, system)).toList();
    }

    private static String startingWords(String ide) {
        return STARTING_WORDS + (IDES.contains(ide) ? ide : UNKNOWN_IDE);
    }

    private static String copyLine(OpenAnswer answer, ExercisePlace place) {
        return answer.fileName().flatMap(name -> answer.line().map(line -> name + ":" + line))
                .orElseGet(place::copyLine);
    }

    private static String keysWords(String ide, SystemName system) {
        return KEYS_WORDS + ide + (system.isMac() ? ON_A_MAC : "");
    }
}

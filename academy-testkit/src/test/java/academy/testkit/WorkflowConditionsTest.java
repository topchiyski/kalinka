package academy.testkit;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * No condition in a workflow asks {@code hashFiles} whether a file exists. A step with such a
 * condition is skipped when the file is missing, and a job that skips its steps is green, so it
 * says all is well and has checked nothing. Without the condition, a missing file makes the job
 * red. {@code hashFiles} outside a condition, as in a cache key, is fine. The fixture under
 * {@code workflow-fixtures/skips-without-a-file} proves the check fails.
 */
class WorkflowConditionsTest {

    static final String FIXTURE = "academy-testkit/src/test/resources/workflow-fixtures/skips-without-a-file";

    /** An {@code if} key, first in its line or first in a step; group 1 is all that stands before it. */
    static final Pattern CONDITION = Pattern.compile("^(\\s*(?:-\\s+)?)[\"']?if[\"']?\\s*:(.*)$");

    @Test
    void noWorkflowConditionAsksWhetherAFileExists() {
        assertThat(conditionsOnFiles(RepoRoot.find()))
                .as("conditions in .github/workflows that skip a step or a job when a file is missing")
                .isEmpty();
    }

    @Test
    void aConditionThatAsksWhetherAFileExistsIsFound() {
        Path fixture = RepoRoot.find().resolve(FIXTURE);
        assertThat(conditionsOnFiles(fixture))
                .as("the fixture's three conditions on a file, and none of its other lines")
                .containsExactly("ci.yml line 8", "ci.yml line 11", "ci.yml line 16");
    }

    /** "workflow file line number" for each condition that calls {@code hashFiles}. */
    static List<String> conditionsOnFiles(Path root) {
        List<String> found = new ArrayList<>();
        Path workflows = root.resolve(".github").resolve("workflows");
        try (Stream<Path> files = Files.list(workflows)) {
            for (Path file : files.filter(path -> path.toString().matches(".*\\.ya?ml")).sorted().toList()) {
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int index = 0; index < lines.size(); index++) {
                    Matcher condition = CONDITION.matcher(lines.get(index));
                    if (condition.matches() && callsHashFiles(wholeCondition(lines, index, condition))) {
                        found.add(file.getFileName() + " line " + (index + 1));
                    }
                }
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
        return found;
    }

    // YAML reads every deeper line under the key as part of the condition, so hashFiles may stand there.
    private static String wholeCondition(List<String> lines, int index, Matcher condition) {
        int keyColumn = condition.group(1).length();
        StringBuilder text = new StringBuilder(condition.group(2));
        for (String line : lines.subList(index + 1, lines.size())) {
            if (!line.isBlank() && line.length() - line.stripLeading().length() <= keyColumn) {
                break;
            }
            text.append(' ').append(line);
        }
        return text.toString();
    }

    // GitHub reads function names without regard to case, so the check does too.
    private static boolean callsHashFiles(String condition) {
        return condition.toLowerCase(Locale.ROOT).contains("hashfiles");
    }
}

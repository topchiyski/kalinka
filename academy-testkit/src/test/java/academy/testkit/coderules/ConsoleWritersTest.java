package academy.testkit.coderules;

import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The list of console writers: a listed class may print, and the same class in an unlisted file may not. */
class ConsoleWritersTest {

    private static final String FOLDER = CodeRulesCheck.FIXTURES + "console-writers/";

    final Path root = RepoRoot.find();
    final CodeRulesCheck check = new CodeRulesCheck();
    final ConsoleWriters listedOnly = ConsoleWriters.of(List.of(FOLDER + "listed/LearnerConsole.java | LearnerConsole"
            + " | the fixture's one writer | 2026-12-16 | 2027-06-16"));

    @Test
    @TestCase("TEST-CONDITION-CONTENT-34")
    void aListedClassPrintsWithoutAFinding() {
        List<Finding> findings = check.findingsInFolder(root, FOLDER + "listed", listedOnly);

        assertThat(findings).as("findings in the listed writer").extracting(Finding::kind)
                .doesNotContain(FindingKind.CONSOLE_PRINT);
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-34")
    void theSameClassInAFileTheListDoesNotNameIsAFinding() {
        List<Finding> findings = check.findingsInFolder(root, FOLDER + "unlisted", listedOnly);

        assertThat(findings).as("findings in the unlisted writer").extracting(Finding::kind)
                .containsExactly(FindingKind.CONSOLE_PRINT);
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-34")
    void aLineWithoutFiveFieldsIsRefused() {
        assertThatThrownBy(() -> ConsoleWriters.of(List.of("tools/launcher/Academy.java | LearnerConsole")))
                .as("a line with two fields")
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("expected 5 (file | class | why | dated | review)");
    }
}

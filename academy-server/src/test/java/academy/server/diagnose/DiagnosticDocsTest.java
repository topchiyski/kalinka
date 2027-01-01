package academy.server.diagnose;

import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** The guide, the privacy note and the issue forms say what the diagnose command promises, in the same words. */
class DiagnosticDocsTest {

    static final Path ROOT = RepoRoot.find();

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-20")
    void theGuideQuotesTheNoticeWordForWord() throws IOException {
        assertThat(read("docs/diagnostic-bundle.md")).contains(unixLines(DiagnoseCommand.notice()));
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-20")
    void theGuideTellsThePersonToLookInsideAndThatASetupBundleHoldsNoExerciseFile() throws IOException {
        assertThat(read("docs/diagnostic-bundle.md"))
                .contains("Open the zip and read the files before you send it anywhere.")
                .contains("A setup bundle never holds your exercise files.")
                .contains("## When the build fails");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-21")
    void thePrivacyNoteSaysWhatWhyHowLongWhoAndHowToAskForDeletion() throws IOException {
        assertThat(read("docs/privacy.md"))
                .contains("**What is collected.**").contains("**Why.**")
                .contains("deleted").contains("90 days at the most")
                .contains("**Who to contact.** Write to feedback@kalinka.academy")
                .contains("**How to ask for deletion.**")
                .contains("It is read for this dispute only. It is never published or reused in the course without"
                        + " your separate written permission.");
        assertThat(read("docs/privacy.md"))
                .as("the privacy note names every launcher file the grade dispute bundle holds")
                .contains(BundleContents.LAUNCHER_FILES);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-22")
    void theBugReportFormAsksForTheSetupBundleAfterALookInside() throws IOException {
        assertThat(read(".github/ISSUE_TEMPLATE/bug_report.yml"))
                .contains("attach a setup bundle made by ./academy diagnose")
                .contains("after you have opened it and looked inside");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-22")
    void theWrongGradeFormKeepsTheGradeDisputeBundleOutAndNamesTheAddress() throws IOException {
        assertThat(read(".github/ISSUE_TEMPLATE/wrong_grade.yml"))
                .contains("a grade dispute bundle never goes here")
                .contains("Send it by email to feedback@kalinka.academy instead.");
    }

    private static String read(String relative) throws IOException {
        return unixLines(Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8));
    }

    private static String unixLines(String text) {
        return text.replace("\r\n", "\n");
    }
}

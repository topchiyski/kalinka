package academy.server.diagnose;

import academy.core.event.EventJson;
import academy.core.home.AcademyHome;
import academy.testkit.EventBuilder;
import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** What the diagnose command puts in each bundle, what it prints, and what it refuses. */
@Timeout(30)
class DiagnoseCommandTest {

    static final String ITEM = "rest-assured/01-first-request/exercise-1";
    static final String SETUP = BundleFixture.SETUP_NAME + "/";
    static final String GRADE = BundleFixture.GRADE_NAME + "/";

    @TempDir
    Path folder;

    BundleFixture fixture;

    @BeforeEach
    void layout() throws IOException {
        fixture = new BundleFixture(folder);
        Path logs = fixture.home.resolve("logs");
        fixture.write(logs.resolve("kalinka.log"), "newest log line");
        fixture.write(logs.resolve("kalinka.2.log"), "older log line");
        fixture.write(fixture.clone.resolve("target").resolve("academy-launcher.log"), "launcher line");
        fixture.write(fixture.clone.resolve("target").resolve("academy-build.log"), "build line");
        fixture.write(fixture.tests.resolve("lesson01").resolve("FirstRequestExerciseTest.java"), "class Mine {}");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-16")
    void theSetupBundleHoldsTheLogsTheLauncherFilesAndTheReportAndNoExerciseFile() throws IOException {
        int exit = fixture.command(Optional.of("y")).run(List.of());

        assertThat(exit).isEqualTo(DiagnoseCommand.EXIT_OK);
        assertThat(fixture.zip(BundleFixture.SETUP_NAME + ".zip")).containsOnlyKeys(SETUP + "logs/kalinka.log",
                SETUP + "logs/kalinka.2.log", SETUP + "events/events-tail.jsonl",
                SETUP + "launcher/academy-launcher.log", SETUP + "launcher/academy-build.log",
                SETUP + "environment.txt");
        assertThat(fixture.console).as("no question in a setup run").noneMatch(line -> line.contains("[y/N]"));
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-16")
    void theSetupRunListsTheFilesAndTheZipAndSaysItSentNothing() {
        fixture.command(Optional.empty()).run(List.of());

        assertThat(fixture.console).containsExactly("Kalinka made a setup bundle with these files:",
                "  logs/kalinka.log", "  logs/kalinka.2.log", "  events/events-tail.jsonl",
                "  launcher/academy-launcher.log", "  launcher/academy-build.log", "  environment.txt",
                "Bundle: ~" + fixture.home.getFileSystem().getSeparator() + "academy-home"
                        + fixture.home.getFileSystem().getSeparator() + "diagnostics"
                        + fixture.home.getFileSystem().getSeparator() + BundleFixture.SETUP_NAME + ".zip",
                DiagnoseCommand.SENT_NOTHING);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-16")
    void theEventsTailHoldsTheNewest200LinesAndTheNewestFailingRunApart() throws IOException {
        List<String> lines = new ArrayList<>(IntStream.range(0, 250)
                .mapToObj(_ -> EventBuilder.testFinished(ITEM).json()).toList());
        lines.set(10, EventBuilder.testFinished(ITEM).with("status", "FAILED").json());
        lines.set(20, EventBuilder.testFinished(ITEM).with("status", "ABORTED").json());
        String failing = EventBuilder.testFinished(ITEM).with("status", "FAILED").json();
        lines.set(30, failing);
        fixture.write(fixture.home.resolve("events.jsonl"), String.join("\n", lines) + "\n\n");

        fixture.command(Optional.empty()).run(List.of());

        Map<String, String> entries = fixture.zip(BundleFixture.SETUP_NAME + ".zip");
        assertThat(entries.get(SETUP + "events/events-tail.jsonl").lines()).hasSize(200)
                .startsWith(lines.get(50)).endsWith(lines.get(249));
        assertThat(entries.get(SETUP + "events/last-failing-run.jsonl").lines()).containsExactly(failing);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-16")
    void aLauncherFileOverOneMegabyteGoesInByItsLastPartAndSaysSo() throws IOException {
        String older = "o".repeat((int) BundleContents.LAUNCHER_PART);
        fixture.write(fixture.clone.resolve("target").resolve("academy-server.log"), older + "\nthe last run");

        fixture.command(Optional.empty()).run(List.of());

        String text = fixture.zip(BundleFixture.SETUP_NAME + ".zip").get(SETUP + "launcher/academy-server.log");
        assertThat(text).startsWith(BundleContents.CUT).endsWith("\nthe last run");
        assertThat(text.length()).isEqualTo(BundleContents.CUT.length() + System.lineSeparator().length()
                + (int) BundleContents.LAUNCHER_PART);
        assertThat(fixture.zip(BundleFixture.SETUP_NAME + ".zip").get(SETUP + "launcher/academy-build.log"))
                .isEqualTo("build line");
    }

    // A hidden bug never carries a hint in a valid event (GRADER-RULE-5), so the hint that must stay out is a
    // visible bug's.
    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-17")
    void theGradeBundleAddsTheNewestVerdictOfEachItemWithoutHints() throws IOException {
        fixture.write(fixture.home.resolve("events.jsonl"), String.join("\n",
                EventBuilder.testFinished(ITEM).with("status", "FAILED")
                        .bug("missing-404", "ESCAPED", false, "an old hint").json(),
                EventBuilder.testFinished("rest-assured/02-response-body/exercise-1")
                        .bug("wrong-title", "CAUGHT", false, null).json(),
                EventBuilder.testFinished(ITEM)
                        .bug("missing-404", "CAUGHT", false, "a hint").bug("hidden-bug-1", "ESCAPED", true, null)
                        .json()) + "\n");

        fixture.command(Optional.of("n")).run(List.of(BundleKind.GRADE_FLAG));

        String verdicts = fixture.zip(BundleFixture.GRADE_NAME + ".zip").get(GRADE + "verdicts.txt");
        assertThat(verdicts.lines()).containsExactly(ITEM + ": PASSED", "  missing-404 CAUGHT",
                "  hidden-bug-1 ESCAPED (hidden)", "rest-assured/02-response-body/exercise-1: PASSED",
                "  wrong-title CAUGHT");
        assertThat(verdicts).as("no hint in the verdicts").doesNotContain("hint");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-17")
    void aLineTheEventReaderRefusesNeverBecomesTheNewestVerdict() throws IOException {
        String refused = EventBuilder.testFinished(ITEM)
                .bug("missing-404", "CAUGHT", false, "a hint").bug("hidden-bug-1", "ESCAPED", true, "secret").json();
        fixture.write(fixture.home.resolve("events.jsonl"), String.join("\n",
                EventBuilder.testFinished(ITEM).with("status", "FAILED")
                        .bug("missing-404", "ESCAPED", false, "an old hint").json(), refused) + "\n");

        fixture.command(Optional.of("n")).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(EventJson.parse(refused)).as("the reader's answer on the refused line alone").isEqualTo(
                new EventJson.Parsed.Corrupt("GRADER-RULE-5: hidden bug hidden-bug-1 must not carry a hint"));
        assertThat(fixture.zip(BundleFixture.GRADE_NAME + ".zip").get(GRADE + "verdicts.txt").lines())
                .containsExactly(ITEM + ": FAILED", "  missing-404 ESCAPED");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-17")
    void aGradeBundleWithNoRunSaysSo() throws IOException {
        fixture.command(Optional.of("n")).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(fixture.zip(BundleFixture.GRADE_NAME + ".zip").get(GRADE + "verdicts.txt"))
                .isEqualTo("no test run recorded yet" + System.lineSeparator());
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-17")
    void aYesAddsTheExerciseFilesOfTheCourse() throws IOException {
        int exit = fixture.command(Optional.of(" Yes ")).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(exit).isEqualTo(DiagnoseCommand.EXIT_OK);
        assertThat(fixture.zip(BundleFixture.GRADE_NAME + ".zip"))
                .containsEntry(GRADE + "exercises/" + BundleFixture.COURSE + "/lesson01/FirstRequestExerciseTest.java",
                        "class Mine {}")
                .containsKey(GRADE + "verdicts.txt");
        assertThat(fixture.console).contains("Kalinka made a grade dispute bundle with these files:");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-17")
    void exerciseFilesThatFillTheTwoMegabytesExactlyAllGoIn() throws IOException {
        long layoutFile = Files.size(fixture.tests.resolve("lesson01").resolve("FirstRequestExerciseTest.java"));
        int fullFiles = 10;
        for (int number = 0; number < fullFiles; number++) {
            fixture.write(fixture.tests.resolve("lesson02").resolve("Full" + number + "Test.java"),
                    "a".repeat((int) BundleContents.EXERCISE_FILE_CAP));
        }
        long rest = BundleContents.EXERCISE_TOTAL_CAP - fullFiles * BundleContents.EXERCISE_FILE_CAP - layoutFile;
        fixture.write(fixture.tests.resolve("lesson03").resolve("LastTest.java"), "a".repeat((int) rest));

        int exit = fixture.command(Optional.of("y")).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(exit).as("the bundle is made with exactly 2 MB of exercise files")
                .isEqualTo(DiagnoseCommand.EXIT_OK);
        assertThat(fixture.zip(BundleFixture.GRADE_NAME + ".zip").keySet())
                .as("every exercise file, which together hold exactly 2 MB")
                .filteredOn(name -> name.startsWith(GRADE + "exercises/"))
                .hasSize(fullFiles + 2);
        assertThat(fixture.console).as("no file skipped for the 2 MB")
                .noneMatch(line -> line.startsWith(BundleContents.SKIPPED_FULL));
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-17")
    void aFolderNamedLikeAJavaFileIsNotAnExerciseFile() throws IOException {
        Files.createDirectories(fixture.tests.resolve("lesson01").resolve("Notes.java"));
        String exercises = GRADE + "exercises/" + BundleFixture.COURSE + "/lesson01/";

        int exit = fixture.command(Optional.of("y")).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(exit).as("the folder is never read as a file").isEqualTo(DiagnoseCommand.EXIT_OK);
        assertThat(fixture.zip(BundleFixture.GRADE_NAME + ".zip"))
                .as("the folder Notes.java is left out and the real exercise file goes in")
                .doesNotContainKey(exercises + "Notes.java")
                .containsKey(exercises + "FirstRequestExerciseTest.java");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-18")
    void anyOtherArgumentPrintsTheUsageAndWritesNothing() throws IOException {
        for (List<String> arguments : List.of(List.of("--zip"), List.of("grade"), List.of("--grade", "--grade"),
                List.of("--grade", "C:\\Users"))) {
            fixture.console.clear();

            int exit = fixture.command(Optional.of("y")).run(arguments);

            assertThat(exit).as("exit for %s", arguments).isEqualTo(DiagnoseCommand.EXIT_FAILED);
            assertThat(fixture.console).as("console for %s", arguments).containsExactly(DiagnoseCommand.USAGE);
        }
        assertThat(fixture.diagnostics()).doesNotExist();
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-19")
    void theGradeRunPrintsTheNoticeFirstAndBeforeTheZipIsWritten() {
        List<String> notice = DiagnoseCommand.notice().lines().toList();
        List<Boolean> zipFolderWhenPrinted = new ArrayList<>();
        DiagnoseCommand command = new DiagnoseCommand(new AcademyHome(fixture.home, AcademyHome.Source.SYSTEM_PROPERTY),
                Optional.of(fixture.clone), fixture.masker(), BundleFixture.environment(Map.of()),
                new LearnerQuestion(() -> Optional.of("y")), Clock.fixed(BundleFixture.NOW, ZoneOffset.UTC),
                line -> {
                    zipFolderWhenPrinted.add(Files.exists(fixture.diagnostics()));
                    fixture.console.add(line);
                });

        command.run(List.of(BundleKind.GRADE_FLAG));

        assertThat(fixture.console.subList(0, notice.size())).isEqualTo(notice);
        assertThat(fixture.console.get(notice.size())).startsWith("Add your exercise files from ~");
        assertThat(zipFolderWhenPrinted.subList(0, notice.size())).as("diagnostics folder there").containsOnly(false);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-19")
    void theNoticeSaysWhatIsInsideWhereItGoesHowLongItIsKeptAndWhereThePrivacyNoteIs() {
        String notice = DiagnoseCommand.notice();

        assertThat(notice).contains("your exercise files only if you say yes")
                .contains("Send it only to feedback@kalinka.academy")
                .contains("never to a public issue")
                .contains("used to check this one grade and is then deleted")
                .contains("90 days").contains("never published or reused in the course without your separate written"
                        + " permission")
                .contains("docs/privacy.md");
        assertThat(notice).as("the notice names every launcher file the bundle holds")
                .contains(BundleContents.LAUNCHER_FILES);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-19")
    void aSetupRunPrintsNoNotice() {
        fixture.command(Optional.empty()).run(List.of());

        assertThat(fixture.console).noneMatch(line -> line.contains("feedback@kalinka.academy"));
    }

    @Test
    @TestCase("SECURITY-26")
    void everyEntrySitsUnderOneTopFolderNamedLikeTheZip() throws IOException {
        fixture.command(Optional.of("y")).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(fixture.zip(BundleFixture.GRADE_NAME + ".zip").keySet())
                .allMatch(name -> name.startsWith(GRADE) && !name.contains("..") && !name.contains("\\")
                        && !name.contains(":"));
    }

    @Test
    @TestCase("SECURITY-26")
    void aSecondRunInTheSameSecondGetsANewNameAndTheFirstBundleStays() throws IOException {
        fixture.command(Optional.empty()).run(List.of());
        fixture.write(fixture.home.resolve("logs").resolve("kalinka.log"), "a later line");

        fixture.command(Optional.empty()).run(List.of());

        assertThat(fixture.filesInDiagnostics()).containsExactly(BundleFixture.SETUP_NAME + "-2.zip",
                BundleFixture.SETUP_NAME + ".zip");
        assertThat(fixture.zip(BundleFixture.SETUP_NAME + ".zip").get(SETUP + "logs/kalinka.log"))
                .isEqualTo("newest log line");
        assertThat(fixture.console).last().isEqualTo(DiagnoseCommand.SENT_NOTHING);
    }

    @Test
    @TestCase("SECURITY-29")
    void withoutTheCloneTheCommandReadsNothingAndSaysHowToRunIt() throws IOException {
        DiagnoseCommand command = new DiagnoseCommand(new AcademyHome(fixture.home, AcademyHome.Source.SYSTEM_PROPERTY),
                Optional.empty(), fixture.masker(), BundleFixture.environment(Map.of()),
                new LearnerQuestion(() -> Optional.of("y")), Clock.fixed(BundleFixture.NOW, ZoneOffset.UTC),
                fixture.console::add);

        int exit = command.run(List.of(BundleKind.GRADE_FLAG));

        assertThat(exit).isEqualTo(DiagnoseCommand.EXIT_FAILED);
        assertThat(fixture.console).containsExactly(DiagnoseCommand.NO_CLONE);
        assertThat(fixture.diagnostics()).doesNotExist();
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-18")
    void theCommandOfThisComputerRefusesAnUnknownArgument() {
        AcademyHome home = new AcademyHome(fixture.home, AcademyHome.Source.SYSTEM_PROPERTY);

        assertThat(DiagnoseCommand.forThisComputer(home).run(List.of("--zip"))).isEqualTo(DiagnoseCommand.EXIT_FAILED);
        assertThat(fixture.diagnostics()).doesNotExist();
    }
}

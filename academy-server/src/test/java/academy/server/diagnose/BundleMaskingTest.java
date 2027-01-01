package academy.server.diagnose;

import academy.testkit.EventBuilder;
import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A line that names the person, written into each kind of file the bundle holds, leaves nothing that names them: not
 * in a file, not in a file's name and not on the console. The event id stays, so the line stays useful.
 */
class BundleMaskingTest {

    static final Pattern USER_WORD = Pattern.compile("(?i)(?<![A-Za-z0-9])" + BundleFixture.USER + "(?![A-Za-z0-9])");

    @TempDir
    Path folder;

    BundleFixture fixture;
    Map<String, String> entries;

    @BeforeEach
    void bundleWithTheRevealingLineEverywhere() throws IOException {
        fixture = new BundleFixture(folder);
        String line = fixture.revealingLine();
        fixture.write(fixture.home.resolve("logs").resolve("kalinka.log"), line + System.lineSeparator());
        fixture.write(fixture.home.resolve("events.jsonl"),
                EventBuilder.testFinished("rest-assured/01-first-request/exercise-1").with("status", "FAILED")
                        .error(line).json() + System.lineSeparator());
        fixture.write(fixture.clone.resolve("target").resolve("academy-server.log"), line);
        fixture.write(fixture.tests.resolve(BundleFixture.USER).resolve("MyTest.java"), "// " + line);
        EnvironmentReport environment = new EnvironmentReport(
                Map.of("os.name", line, "os.version", "1", "java.version", line)::get,
                Map.<String, String>of()::get, () -> true);

        int exit = fixture.command(Optional.of("yes"), environment).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(exit).isZero();
        entries = fixture.zip(BundleFixture.GRADE_NAME + ".zip");
    }

    @Test
    @TestCase("SECURITY-24")
    void eachKindOfFileHoldsTheLineMasked() {
        String prefix = BundleFixture.GRADE_NAME + "/";

        assertThat(entries).containsKeys(prefix + "logs/kalinka.log", prefix + "events/events-tail.jsonl",
                prefix + "events/last-failing-run.jsonl", prefix + "launcher/academy-server.log",
                prefix + "environment.txt");
        assertThat(entries.get(prefix + "logs/kalinka.log")).contains("[masked]").contains("~");
    }

    @Test
    @TestCase("SECURITY-24")
    void noFileHoldsTheHomePathTheUserTheMachineOrTheSecret() {
        entries.forEach((name, text) -> assertThat(text).as(name)
                .doesNotContain(fixture.userHome.toString())
                .doesNotContain(fixture.userHome.toString().replace('\\', '/'))
                .doesNotContainIgnoringCase(BundleFixture.MACHINE)
                .doesNotContain(BundleFixture.SECRET)
                .doesNotContainPattern(USER_WORD));
    }

    @Test
    @TestCase("SECURITY-24")
    void noFileNameAndNoConsoleLineNamesTheUser() {
        assertThat(entries.keySet()).as("bundle names").noneMatch(name -> USER_WORD.matcher(name).find())
                .anyMatch(name -> name.endsWith("/exercises/" + BundleFixture.COURSE + "/_masked_/MyTest.java"));
        assertThat(fixture.console).as("console").noneMatch(line -> line.contains(fixture.userHome.toString())
                || USER_WORD.matcher(line).find());
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-25")
    void theEventIdSurvivesInTheLogFile() {
        assertThat(entries.get(BundleFixture.GRADE_NAME + "/logs/kalinka.log")).contains(BundleFixture.EVENT_ID);
    }
}

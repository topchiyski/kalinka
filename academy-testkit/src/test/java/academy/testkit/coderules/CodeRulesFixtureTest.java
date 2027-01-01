package academy.testkit.coderules;

import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Java rules check on its breaking fixtures: one folder per kind of finding, which the check must report as
 * that kind, and one folder of the shapes the rules allow, which must give no finding. A broken Javadoc is the
 * compiler's to find, with the arguments the build gives it.
 */
class CodeRulesFixtureTest {

    // Each argument of the build's Javadoc check, as the root pom writes it.
    private static final Pattern DOCLINT_ARGUMENT = Pattern.compile("<arg>(-Xdoclint[^<]*)</arg>");

    final Path root = RepoRoot.find();
    final CodeRulesCheck check = new CodeRulesCheck();

    @ParameterizedTest
    @TestCase("TEST-CONDITION-CONTENT-31")
    @EnumSource(value = FindingKind.class, mode = EnumSource.Mode.EXCLUDE, names = "NO_ROW")
    void eachBreakingFixtureIsReportedAsItsKind(FindingKind kind) {
        String fixture = CodeRulesCheck.FIXTURES + kind.fixtureFolder();

        List<Finding> findings = check.findingsInFolder(root, fixture);

        assertThat(findings).as("findings in the %s fixture %s", kind, fixture)
                .isNotEmpty()
                .extracting(Finding::kind)
                .containsOnly(kind);
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-31")
    void theShapesTheRulesAllowGiveNoFinding() {
        String fixture = CodeRulesCheck.FIXTURES + "allowed";

        List<Finding> findings = check.findingsInFolder(root, fixture);

        assertThat(Finding.report(findings)).as("findings in the allowed shapes fixture %s", fixture).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-33")
    void eachFormOfAConsolePrintIsAFindingOfItsOwn() {
        String fixture = CodeRulesCheck.FIXTURES + FindingKind.CONSOLE_PRINT.fixtureFolder();

        List<Finding> findings = check.findingsInFolder(root, fixture);

        assertThat(findings).as("the console print findings in %s, one per file", fixture)
                .extracting(finding -> Path.of(finding.path()).getFileName().toString())
                .containsExactlyInAnyOrder("PrintsAStackTrace.java", "PrintsWithSystemErr.java",
                        "PrintsWithSystemOut.java");
    }

    @Test
    void aJavaFileThatNoRowNamesHasNoRules() {
        PathTable table = PathTable.ofThisRepository();

        assertThat(table.groupsFor("docs/Stray.java")).as("the rule groups of a Java file under docs").isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-32")
    void aBrokenJavadocFailsTheCompileWithTheBuildsArguments(@TempDir Path classes) throws IOException {
        List<String> doclint = doclintArguments(root.resolve("pom.xml"));
        Path fixture = root.resolve(CodeRulesCheck.FIXTURES + "javadoc-broken/BrokenJavadoc.java");

        List<String> errors = compileErrors(fixture, doclint, classes);

        assertThat(doclint).as("the Javadoc check arguments in the root pom").isNotEmpty();
        assertThat(errors).as("compile errors of %s with %s", fixture, doclint)
                .anyMatch(error -> error.contains("unterminated inline tag"));
    }

    private static List<String> doclintArguments(Path pom) throws IOException {
        return DOCLINT_ARGUMENT.matcher(Files.readString(pom, StandardCharsets.UTF_8)).results()
                .map(argument -> argument.group(1))
                .toList();
    }

    private static List<String> compileErrors(Path source, List<String> doclint, Path classes) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager fileManager =
                     compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            List<String> options = new ArrayList<>(doclint);
            options.addAll(List.of("-proc:none", "-d", classes.toString()));
            compiler.getTask(null, fileManager, diagnostics, options, null,
                    fileManager.getJavaFileObjects(source)).call();
        }
        return diagnostics.getDiagnostics().stream()
                .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                .map(diagnostic -> diagnostic.getMessage(Locale.ROOT))
                .toList();
    }
}

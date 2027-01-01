package academy.core.home;

import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Decision table of docs/testing/test-design/event-log-and-home.md, "Academy home resolution". */
class AcademyHomeResolverTest {

    @TempDir
    Path tmp;

    final Map<String, String> properties = new HashMap<>();
    final Map<String, String> environment = new HashMap<>();
    final List<String> warnings = new ArrayList<>();

    Path repo;
    Path module;
    Path userHome;

    @BeforeEach
    void layout() throws IOException {
        repo = Files.createDirectories(tmp.resolve("repo"));
        Files.createDirectories(repo.resolve(".mvn"));
        module = Files.createDirectories(repo.resolve("academy-core"));
        userHome = Files.createDirectories(tmp.resolve("user"));
    }

    AcademyHome resolveFrom(Path workingDirectory) {
        AcademyHomeResolver.Inputs inputs = new AcademyHomeResolver.Inputs(properties::get, environment::get,
                workingDirectory, userHome);
        return new AcademyHomeResolver(inputs, warnings::add).resolve();
    }

    void localProperties(String content) throws IOException {
        Files.writeString(repo.resolve(AcademyHomeResolver.LOCAL_PROPERTIES), content, StandardCharsets.UTF_8);
    }

    static String forward(Path path) {
        return path.toString().replace('\\', '/');
    }

    Path defaultHome() {
        return userHome.resolve(".kalinka").resolve("profiles").resolve("default").toAbsolutePath().normalize();
    }

    @Test
    @TestCase("TEST-CONDITION-HOME-01")
    void systemPropertyAloneWins() {
        properties.put("academy.home", tmp.resolve("from-property").toString());

        AcademyHome home = resolveFrom(repo);

        assertThat(home.path()).isEqualTo(tmp.resolve("from-property").toAbsolutePath().normalize());
        assertThat(home.source()).isEqualTo(AcademyHome.Source.SYSTEM_PROPERTY);
        assertThat(home.isDefault()).isFalse();
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-HOME-02")
    void systemPropertyWinsOverEnvironmentAndFile() throws IOException {
        properties.put("academy.home", tmp.resolve("from-property").toString());
        environment.put("ACADEMY_HOME", tmp.resolve("from-env").toString());
        localProperties("academy.home=" + forward(tmp.resolve("from-file")) + "\n");

        AcademyHome home = resolveFrom(repo);

        assertThat(home.path()).isEqualTo(tmp.resolve("from-property").toAbsolutePath().normalize());
        assertThat(home.source()).isEqualTo(AcademyHome.Source.SYSTEM_PROPERTY);
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-HOME-03")
    void environmentWinsOverFile() throws IOException {
        environment.put("ACADEMY_HOME", tmp.resolve("from-env").toString());
        localProperties("academy.home=" + forward(tmp.resolve("from-file")) + "\n");

        AcademyHome home = resolveFrom(repo);

        assertThat(home.path()).isEqualTo(tmp.resolve("from-env").toAbsolutePath().normalize());
        assertThat(home.source()).isEqualTo(AcademyHome.Source.ENVIRONMENT);
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-HOME-04")
    void fileWithAnAbsolutePathIsUsed() throws IOException {
        localProperties("# author's dev profile\nacademy.home=" + forward(tmp.resolve("from-file")) + "\n");

        AcademyHome home = resolveFrom(repo);

        assertThat(home.path()).isEqualTo(tmp.resolve("from-file").toAbsolutePath().normalize());
        assertThat(home.source()).isEqualTo(AcademyHome.Source.LOCAL_PROPERTIES);
        assertThat(home.isDefault()).isFalse();
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-HOME-05")
    void nothingSetGivesTheDefaultProfile() {
        AcademyHome home = resolveFrom(repo);

        assertThat(home.path()).isEqualTo(defaultHome());
        assertThat(home.path()).endsWithRaw(Path.of(".kalinka", "profiles", "default"));
        assertThat(home.source()).isEqualTo(AcademyHome.Source.DEFAULT);
        assertThat(home.isDefault()).isTrue();
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-HOME-05")
    void blankValuesCountAsNotSet() {
        properties.put("academy.home", "   ");
        environment.put("ACADEMY_HOME", "");

        assertThat(resolveFrom(repo).path()).isEqualTo(defaultHome());
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-HOME-06")
    void relativeFileValueResolvesAgainstTheRepoRootNotTheModuleFolder() throws IOException {
        localProperties("academy.home=target/academy-dev\n");

        AcademyHome home = resolveFrom(module);

        assertThat(home.path()).isEqualTo(repo.resolve("target").resolve("academy-dev").toAbsolutePath().normalize());
        assertThat(home.path()).isNotEqualTo(module.resolve("target").resolve("academy-dev").toAbsolutePath().normalize());
        assertThat(home.source()).isEqualTo(AcademyHome.Source.LOCAL_PROPERTIES);
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-HOME-07")
    void fileWithoutTheKeyGivesTheDefaultAndOneWarning() throws IOException {
        localProperties("other.key=value\n");

        AcademyHome home = resolveFrom(repo);

        assertThat(home.path()).isEqualTo(defaultHome());
        assertThat(home.isDefault()).isTrue();
        assertThat(warnings).singleElement().asString()
                .contains(repo.resolve(AcademyHomeResolver.LOCAL_PROPERTIES).toString());
    }

    @Test
    @TestCase("TEST-CONDITION-HOME-07")
    void fileWithAnEmptyValueGivesTheDefaultAndOneWarning() throws IOException {
        localProperties("academy.home=   \n");

        AcademyHome home = resolveFrom(module);

        assertThat(home.path()).isEqualTo(defaultHome());
        assertThat(warnings).singleElement().asString()
                .contains(repo.resolve(AcademyHomeResolver.LOCAL_PROPERTIES).toString());
    }

    @Test
    @TestCase("TEST-CONDITION-HOME-08")
    void noMvnFolderAnywhereGivesTheDefaultWithoutException() throws IOException {
        assertThat(AcademyHomeResolver.findRepoRoot(tmp)).as("precondition: no .mvn above the temp folder").isEmpty();
        Path noRepo = Files.createDirectories(tmp.resolve("no-repo").resolve("sub"));
        Files.writeString(tmp.resolve("no-repo").resolve(AcademyHomeResolver.LOCAL_PROPERTIES),
                "academy.home=" + forward(tmp.resolve("ignored")) + "\n");

        AcademyHome home = resolveFrom(noRepo);

        assertThat(home.path()).isEqualTo(defaultHome());
        assertThat(home.isDefault()).isTrue();
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-HOME-08")
    void missingWorkingDirectoryAndUserHomeNeverThrow() {
        userHome = tmp.resolve("missing-user");

        AcademyHome home = resolveFrom(tmp.resolve("missing").resolve("deeper"));

        assertThat(home.path()).isEqualTo(defaultHome());
        assertThat(Files.exists(home.path())).isFalse();
        assertThat(warnings).isEmpty();
    }

    @Test
    void unreadableFileGivesTheDefaultAndOneWarningNamingIt() throws IOException {
        Files.createDirectories(repo.resolve(AcademyHomeResolver.LOCAL_PROPERTIES));

        assertThat(resolveFrom(repo).path()).isEqualTo(defaultHome());
        assertThat(warnings).singleElement().asString()
                .contains(repo.resolve(AcademyHomeResolver.LOCAL_PROPERTIES).toString());
    }

    @Test
    void malformedEscapeInTheFileGivesTheDefaultAndOneWarning() throws IOException {
        localProperties("academy.home=C:\\u12\n");

        assertThat(resolveFrom(repo).path()).isEqualTo(defaultHome());
        assertThat(warnings).singleElement().asString().contains(AcademyHomeResolver.LOCAL_PROPERTIES);
    }

    @Test
    void fileIsReadAsUtf8() throws IOException {
        localProperties("academy.home=target/профиль dev\n");

        assertThat(resolveFrom(repo).path()).isEqualTo(repo.resolve("target").resolve("профиль dev").toAbsolutePath().normalize());
    }

    @Test
    void invalidSystemPropertyPathWarnsAndTheNextSourceWins() {
        properties.put("academy.home", "bad\u0000path");
        environment.put("ACADEMY_HOME", tmp.resolve("from-env").toString());

        AcademyHome home = resolveFrom(repo);

        assertThat(home.source()).isEqualTo(AcademyHome.Source.ENVIRONMENT);
        assertThat(warnings).singleElement().asString().contains("system property academy.home");
    }

    @Test
    void invalidEnvironmentPathWarnsAndTheDefaultWins() {
        environment.put("ACADEMY_HOME", "bad\u0000path");

        assertThat(resolveFrom(repo).source()).isEqualTo(AcademyHome.Source.DEFAULT);
        assertThat(warnings).singleElement().asString().contains("environment variable ACADEMY_HOME");
    }

    @Test
    void invalidFilePathWarnsOnceAndTheDefaultWins() throws IOException {
        localProperties("academy.home=bad\\u0000path\n");

        assertThat(resolveFrom(repo).source()).isEqualTo(AcademyHome.Source.DEFAULT);
        assertThat(warnings).singleElement().asString().contains(AcademyHomeResolver.LOCAL_PROPERTIES);
    }

    @Test
    void relativeSystemPropertyAndEnvironmentValuesResolveAgainstTheWorkingDirectory() {
        properties.put("academy.home", " dev/../dev-home ");

        assertThat(resolveFrom(module).path()).isEqualTo(module.resolve("dev-home").toAbsolutePath().normalize());

        properties.clear();
        environment.put("ACADEMY_HOME", "env-home");
        assertThat(resolveFrom(module).path()).isEqualTo(module.resolve("env-home").toAbsolutePath().normalize());
    }

    @Test
    void theRepoRootIsTheNearestFolderWithMvnIncludingTheStartFolder() throws IOException {
        Path nested = Files.createDirectories(module.resolve("inner"));
        Files.createDirectories(nested.resolve(".mvn"));

        assertThat(AcademyHomeResolver.findRepoRoot(nested.resolve("x").resolve("y"))).contains(nested);
        assertThat(AcademyHomeResolver.findRepoRoot(nested)).contains(nested);
        assertThat(AcademyHomeResolver.findRepoRoot(module)).contains(repo);
    }

    @Test
    void aMvnFileIsNotAMvnFolder() throws IOException {
        Path other = Files.createDirectories(tmp.resolve("other"));
        Files.writeString(other.resolve(".mvn"), "not a folder");

        assertThat(AcademyHomeResolver.findRepoRoot(other)).isEmpty();
    }

    @Test
    void fromRuntimeReadsTheBuildsSafetyNetProperty() {
        AcademyHome home = AcademyHomeResolver.fromRuntime().resolve();

        assertThat(home.source()).isEqualTo(AcademyHome.Source.SYSTEM_PROPERTY);
        assertThat(home.path()).isEqualTo(Path.of(System.getProperty("academy.home")).toAbsolutePath().normalize());
        assertThat(home.path().toString()).contains("test-academy-home");
    }

    @Test
    void fromRuntimeWithItsOwnWarningsFindsTheSameHome() {
        AcademyHome home = AcademyHomeResolver.fromRuntime(warnings::add).resolve();

        assertThat(home).isEqualTo(AcademyHomeResolver.fromRuntime().resolve());
        assertThat(warnings).isEmpty();
    }
}

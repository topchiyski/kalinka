package academy.server.diagnose;

import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The environment report holds five fixed facts and nothing a proxy setting or the environment could carry. */
class EnvironmentReportTest {

    static final String PROXY = "http://proxyuser:proxysecret@proxyhost.example:3128";

    @TempDir
    Path folder;

    @Test
    @TestCase("SECURITY-23")
    void aProxyWithAUserAndAPasswordIsReportedOnlyAsSet() {
        String text = BundleFixture.environment(Map.of("HTTPS_PROXY", PROXY)).text();

        assertThat(text).contains("proxy set: true")
                .doesNotContain("proxyuser").doesNotContain("proxysecret").doesNotContain("proxyhost");
    }

    @Test
    @TestCase("SECURITY-23")
    void theReportHoldsTheFiveFactsAndNothingElse() {
        EnvironmentReport report = new EnvironmentReport(
                Map.of("os.name", "Linux", "os.version", "6.8", "java.version", "25.0.5")::get,
                Map.<String, String>of()::get, () -> false);

        assertThat(report.text().lines()).containsExactly("operating system: Linux 6.8", "Java: 25.0.5",
                "IDE: not known", "port 8080 free: false", "proxy set: false");
    }

    @Test
    @TestCase("SECURITY-23")
    void aProxyPropertyCountsAndABlankOneDoesNot() {
        EnvironmentReport set = new EnvironmentReport(Map.of("socksProxyHost", "proxy.example")::get,
                Map.<String, String>of()::get, () -> true);
        EnvironmentReport blank = new EnvironmentReport(Map.of("http.proxyHost", "  ")::get,
                Map.of("http_proxy", "")::get, () -> true);

        assertThat(set.text()).contains("proxy set: true").doesNotContain("proxy.example");
        assertThat(blank.text()).contains("proxy set: false");
    }

    @Test
    @TestCase("SECURITY-23")
    void aMissingPropertyIsNotKnown() {
        EnvironmentReport report = new EnvironmentReport(Map.<String, String>of()::get, Map.<String, String>of()::get,
                () -> true);

        assertThat(report.text().lines()).startsWith("operating system: not known not known", "Java: not known");
    }

    @Test
    @TestCase("SECURITY-23")
    void theReportOfThisComputerNamesItsJava() {
        assertThat(EnvironmentReport.forThisComputer().text())
                .contains("Java: " + System.getProperty("java.version"));
    }

    @Test
    @TestCase("SECURITY-23")
    void aProxyAddressInALogFileLeavesNeitherTheUserNorThePasswordInTheBundle() throws Exception {
        BundleFixture fixture = new BundleFixture(folder);
        fixture.write(fixture.home.resolve("logs").resolve("kalinka.log"), "proxy from HTTPS_PROXY " + PROXY);

        fixture.command(Optional.empty(), BundleFixture.environment(Map.of("HTTPS_PROXY", PROXY))).run(List.of());

        assertThat(fixture.zip(BundleFixture.SETUP_NAME + ".zip").values()).as("bundle files")
                .noneMatch(text -> text.contains("proxyuser") || text.contains("proxysecret"));
    }
}

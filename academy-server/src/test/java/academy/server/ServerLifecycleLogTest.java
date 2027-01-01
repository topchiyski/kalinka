package academy.server;

import academy.core.home.AcademyHome;
import academy.testkit.TestCase;
import ch.qos.logback.classic.Level;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** The server's own start and stop lines: what they name, and the home with the user's home as "~". */
class ServerLifecycleLogTest {

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-01")
    void theStartLineNamesTheVersionTheHomeThePortAndTheProfile() {
        Path home = Path.of(System.getProperty("user.home"), "kalinka-dev");
        ServerLifecycleLog lifecycle = new ServerLifecycleLog(new AcademyHome(home, AcademyHome.Source.ENVIRONMENT));

        try (LogLines log = LogLines.of(ServerLifecycleLog.class)) {
            lifecycle.started("8080");

            assertThat(log.at(Level.INFO)).as("start line").containsExactly("Kalinka server started: version not known,"
                    + " academy home ~" + File.separator + "kalinka-dev, port 8080, profile development");
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-01")
    void theDefaultHomeIsTheDefaultProfile() {
        Path home = Path.of(System.getProperty("user.home"), ".kalinka", "profiles", "default");
        ServerLifecycleLog lifecycle = new ServerLifecycleLog(new AcademyHome(home, AcademyHome.Source.DEFAULT));

        try (LogLines log = LogLines.of(ServerLifecycleLog.class)) {
            lifecycle.started("8080");

            assertThat(log.at(Level.INFO)).singleElement().asString().endsWith("profile default");
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-01")
    void theStopLineSaysTheServerStopped() {
        ServerLifecycleLog lifecycle = new ServerLifecycleLog(
                new AcademyHome(Path.of("dev-home"), AcademyHome.Source.SYSTEM_PROPERTY));

        try (LogLines log = LogLines.of(ServerLifecycleLog.class)) {
            lifecycle.stopped();

            assertThat(log.at(Level.INFO)).as("stop line").containsExactly("Kalinka server stopped");
        }
    }
}

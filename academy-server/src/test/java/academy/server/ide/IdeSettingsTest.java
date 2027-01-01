package academy.server.ide;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The switch that lets the finder try the IDE programs no click has proved: off unless the person who starts the
 * server turns it on, by a property or an environment variable, and announced by one log line when it is on.
 */
@ExtendWith(OutputCaptureExtension.class)
class IdeSettingsTest {

    private static final String ANNOUNCEMENT = "open in IDE: the server also tries the IDE programs no real click has"
            + " proved yet";

    @Test
    void theSwitchIsOffUnlessSomeoneTurnsItOn() {
        IdeSettings settings = settingsFrom(new MapPropertySource("nothing set", Map.<String, Object>of()));

        assertThat(settings.tryUnclickedPrograms()).as("the switch with nothing set").isFalse();
    }

    @Test
    void theLaunchWaitIsTenSecondsUnlessSomeoneSetsIt() {
        IdeSettings settings = settingsFrom(new MapPropertySource("nothing set", Map.<String, Object>of()));

        assertThat(settings.launchWait()).as("the launch wait with nothing set").isEqualTo(Duration.ofSeconds(10));
    }

    @Test
    void theSwitchBindsFromTheEnvironmentVariable() {
        // Spring reads upper-case variable names only from a source named as the server's own environment source.
        PropertySource<?> environment = new SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                Map.<String, Object>of("ACADEMY_IDE_TRYUNCLICKEDPROGRAMS", "true"));

        IdeSettings settings = settingsFrom(environment);

        assertThat(settings.tryUnclickedPrograms()).as("the switch with ACADEMY_IDE_TRYUNCLICKEDPROGRAMS=true").isTrue();
    }

    @Test
    void theSwitchBindsFromTheProperty() {
        IdeSettings settings = settingsFrom(new MapPropertySource("properties",
                Map.<String, Object>of("academy.ide.try-unclicked-programs", "true")));

        assertThat(settings.tryUnclickedPrograms()).as("the switch with academy.ide.try-unclicked-programs=true")
                .isTrue();
    }

    @Test
    void withTheSwitchOnTheServerLogsOneLineAtStart(CapturedOutput output) {
        new IdeConfig().ideFinder(new IdeSettings(Duration.ofSeconds(10), true));

        assertThat(output.getAll().split(ANNOUNCEMENT, -1)).as("log lines that announce the switch").hasSize(2);
    }

    @Test
    void withTheSwitchOffTheServerLogsNothingAboutIt(CapturedOutput output) {
        new IdeConfig().ideFinder(new IdeSettings(Duration.ofSeconds(10), false));

        assertThat(output.getAll()).as("the log with the switch off").doesNotContain(ANNOUNCEMENT);
    }

    private static IdeSettings settingsFrom(PropertySource<?> source) {
        return new Binder(ConfigurationPropertySources.from(source)).bindOrCreate("academy.ide", IdeSettings.class);
    }
}

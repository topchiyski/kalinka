package academy.junit;

import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.core.LauncherConfig;
import org.junit.platform.launcher.core.LauncherFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder.request;

/**
 * Runs fixture lesson classes through a nested JUnit Launcher with listener auto-registration
 * switched off, so only the listeners passed in see them, and records what an IDE would show.
 */
public final class NestedLauncher {

    /** One finished test (not a container) as the IDE would report it. */
    public record Finished(String displayName, TestExecutionResult ended) {
        public TestExecutionResult.Status status() {
            return ended.getStatus();
        }

        public Optional<Throwable> throwable() {
            return ended.getThrowable();
        }
    }

    private NestedLauncher() {
    }

    /** Runs the classes with the given listeners (plus the returned recorder) and nothing auto-registered. */
    public static LaunchOutcome run(List<TestExecutionListener> listeners, Class<?>... classes) {
        return run(Map.of(), listeners, classes);
    }

    /** As {@link #run(List, Class[])}, with configuration parameters on the request. */
    public static LaunchOutcome run(Map<String, String> configuration, List<TestExecutionListener> listeners,
                                    Class<?>... classes) {
        Launcher launcher = LauncherFactory.create(LauncherConfig.builder()
                .enableTestExecutionListenerAutoRegistration(false)
                .build());
        LauncherDiscoveryRequest discovery = request()
                .selectors(java.util.Arrays.stream(classes).map(lessonClass -> selectClass(lessonClass)).toList())
                .configurationParameters(configuration)
                .build();
        LaunchOutcome outcome = new LaunchOutcome();
        List<TestExecutionListener> all = new ArrayList<>(listeners);
        all.add(outcome);
        launcher.execute(discovery, all.toArray(TestExecutionListener[]::new));
        return outcome;
    }

    public static LaunchOutcome run(TestExecutionListener listener, Class<?>... classes) {
        return run(List.of(listener), classes);
    }

    public static LaunchOutcome runWithoutListener(Class<?>... classes) {
        return run(List.of(), classes);
    }
}

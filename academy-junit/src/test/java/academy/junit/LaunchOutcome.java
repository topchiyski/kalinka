package academy.junit;

import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What a {@link NestedLauncher} run reported: finished tests, skipped nodes and published report entries. */
public final class LaunchOutcome implements TestExecutionListener {

    public final List<NestedLauncher.Finished> tests = new ArrayList<>();
    /** Finished containers that come from a method, for example a test factory. */
    public final List<NestedLauncher.Finished> methodContainers = new ArrayList<>();
    public final List<String> skipped = new ArrayList<>();
    public final List<Map<String, String>> reportEntries = new ArrayList<>();

    @Override
    public synchronized void executionFinished(TestIdentifier node, TestExecutionResult ended) {
        if (node.isTest()) {
            tests.add(new NestedLauncher.Finished(node.getDisplayName(), ended));
        } else if (node.getSource().filter(MethodSource.class::isInstance).isPresent()) {
            methodContainers.add(new NestedLauncher.Finished(node.getDisplayName(), ended));
        }
    }

    @Override
    public synchronized void executionSkipped(TestIdentifier node, String reason) {
        skipped.add(node.getDisplayName());
    }

    @Override
    public synchronized void reportingEntryPublished(TestIdentifier node, ReportEntry entry) {
        reportEntries.add(entry.getKeyValuePairs());
    }

    public NestedLauncher.Finished only() {
        if (tests.size() != 1) {
            throw new AssertionError("expected exactly one finished test, got " + tests);
        }
        return tests.getFirst();
    }
}

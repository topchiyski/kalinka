package academy.testkit.coderules;

import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The Java rules on every Java file of the repository, each file read by the rules of its row in the path table. */
class CodeRulesRepositoryTest {

    @Test
    @TestCase("TEST-CONDITION-CONTENT-30")
    void everyJavaFileFollowsTheRulesOfItsRow() {
        List<Finding> findings = new CodeRulesCheck().findingsIn(RepoRoot.find());

        assertThat(Finding.report(findings)).as("findings of the Java rules: a count per module and kind, then each")
                .isEmpty();
    }
}

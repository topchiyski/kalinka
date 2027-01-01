package academy.junit.archfixture;

import academy.core.event.Verdict;

/** Breaks TEST-CONDITION-ARCHITECTURE-11: names a verdict constant outside GradingRules. Never run. */
public class NamesAVerdict {

    Verdict decide() {
        return Verdict.CAUGHT;
    }
}

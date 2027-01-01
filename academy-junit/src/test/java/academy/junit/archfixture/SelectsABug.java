package academy.junit.archfixture;

import academy.junit.spi.CurrentBug;

/** Breaks TEST-CONDITION-ARCHITECTURE-09: selects a planted bug without being a target. Never run. */
public class SelectsABug {

    void select() {
        CurrentBug.set("bug-anything");
    }
}

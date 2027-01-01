package academy.junit.grading;

import java.util.Optional;

/** One planted bug as the bug target listed it. A hidden bug never carries a hint (GRADER-RULE-5). */
record PlantedBug(String id, boolean hidden, Optional<String> hint) {

    PlantedBug {
        if (hidden && hint.isPresent()) {
            throw new IllegalArgumentException("GRADER-RULE-5: hidden bug " + id + " must not carry a hint");
        }
    }
}

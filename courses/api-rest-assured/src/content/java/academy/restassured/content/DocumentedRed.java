package academy.restassured.content;

import java.util.List;

/** How a red test ships red, as its lesson says (TEST-CONDITION-CONTENT-20). */
sealed interface DocumentedRed {

    /**
     * Red on the bug-free Shelf: the test fails there, and its message holds every one of these fragments.
     * A red test that is red with other numbers is not red as documented.
     */
    record OnTheCorrectBuild(List<String> fragments) implements DocumentedRed {

        public OnTheCorrectBuild {
            fragments = List.copyOf(fragments);
        }
    }

    /** Red under these bugs: the test ends in an error under each of them and is caught under every other. */
    record ErrorsUnder(List<String> bugs) implements DocumentedRed {
    }
}

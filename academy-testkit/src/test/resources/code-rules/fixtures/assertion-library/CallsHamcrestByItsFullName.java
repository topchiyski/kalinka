package fixtures;

/** Checks a word with a Hamcrest matcher named in full, with no import to give it away. */
class CallsHamcrestByItsFullName {

    void theWordIsShelf() {
        org.hamcrest.MatcherAssert.assertThat("shelf", org.hamcrest.Matchers.equalTo("shelf"));
    }
}

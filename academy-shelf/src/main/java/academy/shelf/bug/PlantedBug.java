package academy.shelf.bug;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Every planted bug of the Shelf, as data, in the order of the planted-bug catalog. Each has the item it grades
 * and the hint shown when it escapes, and a hidden bug has no hint; this is the only place where a bug ID is
 * written, and the endpoint code names the constants.
 */
public enum PlantedBug {

    LESSON_01_BOOK_GET_500("lesson-01-book-get-500", "rest-assured/01-first-request/bad-and-good-example-1",
            "Your test passed while the service answered 500. A response object always exists, so check what it says."),
    LESSON_01_BOOK_GET_TEXT_PLAIN("lesson-01-book-get-text-plain",
            "rest-assured/01-first-request/bad-and-good-example-1", "The body came back as plain text, not JSON."),
    LESSON_01_MISSING_200_EMPTY("lesson-01-missing-200-empty", "rest-assured/01-first-request/exercise-1",
            "The service said 200 OK for a book that does not exist."),
    LESSON_01_MISSING_500("lesson-01-missing-500", "rest-assured/01-first-request/exercise-1",
            "An unknown id crashed the service. \"Not 200\" is not the same as \"the right error\"."),
    LESSON_01_MISSING_204("lesson-01-missing-204", "rest-assured/01-first-request/exercise-1",
            "204 means success with no content. A missing book is not a success."),
    LESSON_01_HIDDEN_BUG_1("lesson-01-hidden-bug-1", "rest-assured/01-first-request/exercise-1"),
    LESSON_02_BAD_AND_GOOD_EXAMPLE_WRONG_TITLE("lesson-02-bad-and-good-example-wrong-title",
            "rest-assured/02-response-bodies/bad-and-good-example-1", "A field was present but held the wrong value."),
    LESSON_02_BAD_AND_GOOD_EXAMPLE_AUTHOR_EMPTY("lesson-02-bad-and-good-example-author-empty",
            "rest-assured/02-response-bodies/bad-and-good-example-1", "An empty string is not null."),
    LESSON_02_ISBN_DROPPED("lesson-02-isbn-dropped", "rest-assured/02-response-bodies/exercise-1",
            "A field disappeared from the response and your test did not notice."),
    LESSON_02_STOCK_AS_STRING("lesson-02-stock-as-string", "rest-assured/02-response-bodies/exercise-1",
            "`stock` arrived as a string. The type is part of the contract."),
    LESSON_02_AUTHOR_FROM_OTHER_BOOK("lesson-02-author-from-other-book", "rest-assured/02-response-bodies/exercise-1",
            "The author belongs to a different book."),
    LESSON_02_HIDDEN_BUG_1("lesson-02-hidden-bug-1", "rest-assured/02-response-bodies/exercise-1"),
    LESSON_03_BAD_AND_GOOD_EXAMPLE_FILTER_IGNORED("lesson-03-bad-and-good-example-filter-ignored",
            "rest-assured/03-collections-and-pagination/bad-and-good-example-1",
            "The list was not empty, but it was not filtered either."),
    LESSON_03_BAD_AND_GOOD_EXAMPLE_FILTER_DROPS_LAST_MATCH("lesson-03-bad-and-good-example-filter-drops-last-match",
            "rest-assured/03-collections-and-pagination/bad-and-good-example-1", "One matching book went missing."),
    LESSON_03_PAGE_OFF_BY_ONE("lesson-03-page-off-by-one", "rest-assured/03-collections-and-pagination/exercise-1",
            "The page started one item too early."),
    LESSON_03_LAST_PAGE_DROPPED("lesson-03-last-page-dropped", "rest-assured/03-collections-and-pagination/exercise-1",
            "The last books of the list are on no page."),
    LESSON_03_TOTAL_IS_PAGE_COUNT("lesson-03-total-is-page-count",
            "rest-assured/03-collections-and-pagination/exercise-1",
            "A count field described the page, not the whole collection."),
    LESSON_03_HIDDEN_BUG_1("lesson-03-hidden-bug-1", "rest-assured/03-collections-and-pagination/exercise-1"),
    LESSON_04_BAD_AND_GOOD_EXAMPLE_NOT_PERSISTED("lesson-04-bad-and-good-example-not-persisted",
            "rest-assured/04-creating-resources/bad-and-good-example-1",
            "The service said \"created\" and then could not find the book."),
    LESSON_04_BAD_AND_GOOD_EXAMPLE_TAGS_DROPPED("lesson-04-bad-and-good-example-tags-dropped",
            "rest-assured/04-creating-resources/bad-and-good-example-1", "Part of what you sent was not stored."),
    LESSON_04_LOCATION_WRONG_ID("lesson-04-location-wrong-id", "rest-assured/04-creating-resources/exercise-1",
            "The `Location` header pointed at a different book."),
    LESSON_04_TITLE_TRUNCATED("lesson-04-title-truncated", "rest-assured/04-creating-resources/exercise-1",
            "A long title came back shorter."),
    LESSON_04_PRICE_ROUNDED("lesson-04-price-rounded", "rest-assured/04-creating-resources/exercise-1",
            "A price changed between what you sent and what was stored."),
    LESSON_04_HIDDEN_BUG_1("lesson-04-hidden-bug-1", "rest-assured/04-creating-resources/exercise-1"),
    LESSON_05_BAD_AND_GOOD_EXAMPLE_PRICE_ZERO_ACCEPTED("lesson-05-bad-and-good-example-price-zero-accepted",
            "rest-assured/05-negative-and-boundary-tests/bad-and-good-example-1",
            "A value just outside the valid range was accepted."),
    LESSON_05_BAD_AND_GOOD_EXAMPLE_PRICE_MAX_EXCLUSIVE("lesson-05-bad-and-good-example-price-max-exclusive",
            "rest-assured/05-negative-and-boundary-tests/bad-and-good-example-1",
            "A value at the edge of the valid range was rejected."),
    LESSON_05_TITLE_MAX_OFF_BY_ONE("lesson-05-title-max-off-by-one",
            "rest-assured/05-negative-and-boundary-tests/exercise-1", "One character too many got through."),
    LESSON_05_TITLE_EMPTY_ACCEPTED("lesson-05-title-empty-accepted",
            "rest-assured/05-negative-and-boundary-tests/exercise-1", "The shortest invalid title got through."),
    LESSON_05_TITLE_MAX_EXCLUSIVE("lesson-05-title-max-exclusive",
            "rest-assured/05-negative-and-boundary-tests/exercise-1", "The longest valid title was rejected."),
    LESSON_05_HIDDEN_BUG_1("lesson-05-hidden-bug-1", "rest-assured/05-negative-and-boundary-tests/exercise-1"),
    LESSON_06_BAD_AND_GOOD_EXAMPLE_SOFT_DELETE("lesson-06-bad-and-good-example-soft-delete",
            "rest-assured/06-updates-deletes-and-isolation/bad-and-good-example-1", "\"Deleted\" did not mean gone."),
    LESSON_06_BAD_AND_GOOD_EXAMPLE_DELETE_WRONG_ID("lesson-06-bad-and-good-example-delete-wrong-id",
            "rest-assured/06-updates-deletes-and-isolation/bad-and-good-example-1",
            "Something was deleted. Was it the right thing?"),
    LESSON_06_PATCH_AS_PUT("lesson-06-patch-as-put", "rest-assured/06-updates-deletes-and-isolation/exercise-1",
            "Fields you did not send were changed."),
    LESSON_06_PATCH_NOT_SAVED("lesson-06-patch-not-saved", "rest-assured/06-updates-deletes-and-isolation/exercise-1",
            "The response and the stored data disagree."),
    LESSON_06_PATCH_IGNORES_ZERO("lesson-06-patch-ignores-zero",
            "rest-assured/06-updates-deletes-and-isolation/exercise-1", "A zero was treated as \"no value\"."),
    LESSON_06_PATCH_TAGS_APPENDED("lesson-06-patch-tags-appended",
            "rest-assured/06-updates-deletes-and-isolation/exercise-1",
            "The tags you sent were added to the ones the book had."),
    LESSON_06_HIDDEN_BUG_1("lesson-06-hidden-bug-1", "rest-assured/06-updates-deletes-and-isolation/exercise-1"),
    LESSON_07_BAD_AND_GOOD_EXAMPLE_READER_CAN_DELETE("lesson-07-bad-and-good-example-reader-can-delete",
            "rest-assured/07-authentication-and-authorization/bad-and-good-example-1",
            "A user without the right role was allowed in."),
    LESSON_07_BAD_AND_GOOD_EXAMPLE_ANONYMOUS_CAN_DELETE("lesson-07-bad-and-good-example-anonymous-can-delete",
            "rest-assured/07-authentication-and-authorization/bad-and-good-example-1",
            "Nobody checked who was asking."),
    LESSON_07_READER_CAN_CREATE("lesson-07-reader-can-create",
            "rest-assured/07-authentication-and-authorization/exercise-1",
            "A user without the right role was allowed in."),
    LESSON_07_ANONYMOUS_GETS_403("lesson-07-anonymous-gets-403",
            "rest-assured/07-authentication-and-authorization/exercise-1",
            "\"Who are you?\" and \"you may not\" are different answers."),
    LESSON_07_INVALID_TOKEN_GETS_403("lesson-07-invalid-token-gets-403",
            "rest-assured/07-authentication-and-authorization/exercise-1",
            "A made-up token was accepted as a real one."),
    LESSON_07_HIDDEN_BUG_1("lesson-07-hidden-bug-1", "rest-assured/07-authentication-and-authorization/exercise-1"),
    LESSON_08_BAD_AND_GOOD_EXAMPLE_PRICE_AS_STRING("lesson-08-bad-and-good-example-price-as-string",
            "rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1", "A field changed type."),
    LESSON_08_BAD_AND_GOOD_EXAMPLE_ID_MISSING("lesson-08-bad-and-good-example-id-missing",
            "rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1",
            "A required field was missing."),
    LESSON_08_TOTAL_AS_STRING("lesson-08-total-as-string",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-1", "A field changed type."),
    LESSON_08_ITEM_MISSING_ISBN("lesson-08-item-missing-isbn",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-1",
            "One item in the list broke the contract."),
    LESSON_08_TAGS_NULL("lesson-08-tags-null", "rest-assured/08-maintainable-suites-and-final-project/exercise-1",
            "Null is not an empty list."),
    LESSON_08_HIDDEN_BUG_1("lesson-08-hidden-bug-1",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-1"),
    LESSON_08_HIDDEN_BUG_2("lesson-08-hidden-bug-2",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-2"),
    LESSON_08_HIDDEN_BUG_3("lesson-08-hidden-bug-3",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-2"),
    LESSON_08_HIDDEN_BUG_4("lesson-08-hidden-bug-4",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-2"),
    LESSON_08_HIDDEN_BUG_5("lesson-08-hidden-bug-5",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-2"),
    LESSON_08_HIDDEN_BUG_6("lesson-08-hidden-bug-6",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-3"),
    LESSON_08_HIDDEN_BUG_7("lesson-08-hidden-bug-7",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-3"),
    LESSON_08_HIDDEN_BUG_8("lesson-08-hidden-bug-8",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-3"),
    LESSON_08_HIDDEN_BUG_9("lesson-08-hidden-bug-9",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-3"),
    LESSON_08_HIDDEN_BUG_14("lesson-08-hidden-bug-14",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-3"),
    LESSON_08_HIDDEN_BUG_10("lesson-08-hidden-bug-10",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-4"),
    LESSON_08_HIDDEN_BUG_11("lesson-08-hidden-bug-11",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-4"),
    LESSON_08_HIDDEN_BUG_12("lesson-08-hidden-bug-12",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-4"),
    LESSON_08_HIDDEN_BUG_13("lesson-08-hidden-bug-13",
            "rest-assured/08-maintainable-suites-and-final-project/exercise-4");

    private final String id;
    private final String item;
    private final Optional<String> hint;

    PlantedBug(String id, String item, String hint) {
        this.id = id;
        this.item = item;
        this.hint = Optional.of(hint);
    }

    PlantedBug(String id, String item) {
        // A hidden bug is graded but never hinted (GRADER-RULE-5).
        this.id = id;
        this.item = item;
        this.hint = Optional.empty();
    }

    /** The bug ID from the planted-bug catalog, as the {@code X-Academy-Bug} header names it. */
    public String id() {
        return id;
    }

    /** The lesson item this bug grades. */
    public String item() {
        return item;
    }

    /** Whether the bug is graded but never hinted (GRADER-RULE-5). */
    public boolean hidden() {
        return hint.isEmpty();
    }

    /** The hint shown when the bug escapes; empty for a hidden bug. */
    public Optional<String> hint() {
        return hint;
    }

    /** The bug with this ID, exactly as written; empty for an unknown ID. */
    public static Optional<PlantedBug> byId(String id) {
        return Arrays.stream(values()).filter(bug -> bug.id.equals(id)).findFirst();
    }

    /** The bugs that grade an item, in catalog order; empty for an item without bugs. */
    public static List<PlantedBug> of(String item) {
        return Arrays.stream(values()).filter(bug -> bug.item.equals(item)).toList();
    }
}

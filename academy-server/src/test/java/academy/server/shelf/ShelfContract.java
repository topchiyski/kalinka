package academy.server.shelf;

import academy.shelf.bug.PlantedBug;
import academy.testkit.RepoRoot;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.DecimalNode;
import tools.jackson.databind.node.IntNode;
import tools.jackson.databind.node.LongNode;
import tools.jackson.databind.node.MissingNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.node.StringNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Shelf contract of courses/api-rest-assured/shelf/shelf-api.md as checks, for the endpoints
 * that exist so far. The seed rows and users are read from the spec itself, so the spec is the
 * oracle. Every request carries the given planted bug selector, or none for the bug-free Shelf.
 * The one source for both HTTP servers of the Shelf: the Kalinka server and the in-process one.
 */
final class ShelfContract {

    static final Path SPEC = Path.of("courses", "api-rest-assured", "shelf", "shelf-api.md");
    static final List<String> MISSING_IDS = List.of("9999", "0", "26", "-1");
    static final String HEADER = "X-Academy-Bug";
    static final Set<Long> BOOK_ONE = Set.of(1L);
    static final Set<Long> BOOK_THREE = Set.of(3L);
    static final String MIRA_IVANOVA_QUERY = "Mira%20Ivanova";
    private static final String NO_SUCH_BUG_ID = "lesson-99-no-such-bug";
    private static final Pattern SEED_ROW = Pattern.compile(
            "^\\| (\\d+) \\| (.+?) \\| (.+?) \\| `(\\d{13})` \\| (\\d+\\.\\d{2}) \\| (\\d+) \\| (.+?) \\|$");
    private static final Pattern USER_ROW = Pattern.compile("^\\| `([a-z0-9]+)` \\| `([a-z0-9-]+)` \\| `([A-Z]+)` \\|$");
    static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    record SeedRow(long id, String title, String author, String isbn, String price, int stock, List<String> tags) {
    }

    record SpecUser(String username, String password, String role) {
    }

    /** A valid book to create, with its price sent with one decimal so the answer must add the second. */
    static final String NEW_BOOK = "{\"title\":\"Contract Tests in Practice\",\"author\":\"Iva Petkova\","
            + "\"isbn\":\"9781111111111\",\"price\":12.5,\"stock\":4,\"tags\":[\"contracts\"]}";
    static final String NEW_BOOK_AS_STORED = "{\"title\":\"Contract Tests in Practice\",\"author\":\"Iva Petkova\","
            + "\"isbn\":\"9781111111111\",\"price\":12.50,\"stock\":4,\"tags\":[\"contracts\"]}";
    static final String REPLACEMENT = "{\"title\":\"Contract Tests, Second Edition\",\"author\":\"Iva Petkova\","
            + "\"isbn\":\"9781111111112\",\"price\":14.00,\"stock\":0}";
    static final String REPLACEMENT_AS_STORED = "{\"title\":\"Contract Tests, Second Edition\","
            + "\"author\":\"Iva Petkova\",\"isbn\":\"9781111111112\",\"price\":14.00,\"stock\":0,\"tags\":[]}";
    static final String PATCH = "{\"stock\":0,\"tags\":[]}";
    static final String PATCHED_AS_STORED = "{\"title\":\"Contract Tests in Practice\",\"author\":\"Iva Petkova\","
            + "\"isbn\":\"9781111111111\",\"price\":12.50,\"stock\":0,\"tags\":[]}";
    /** The spec's example order, and the order the Shelf places for it: every amount with two decimals. */
    static final String SPEC_ORDER = "{\"lines\":[{\"bookId\":7,\"quantity\":5}]}";
    static final String SPEC_ORDER_AS_PLACED = "{\"id\":1,\"owner\":\"reader\",\"lines\":[{\"bookId\":7,"
            + "\"quantity\":5,\"unitPrice\":11.15,\"lineTotal\":55.75}],\"subtotal\":55.75,\"discount\":5.58,"
            + "\"total\":50.17,\"status\":\"PLACED\"}";

    static final List<SeedRow> SEED = new ArrayList<>();
    static final List<SpecUser> USERS = new ArrayList<>();

    static {
        try {
            for (String line : Files.readAllLines(RepoRoot.find().resolve(SPEC), StandardCharsets.UTF_8)) {
                Matcher row = SEED_ROW.matcher(line);
                if (row.matches()) {
                    SEED.add(new SeedRow(Long.parseLong(row.group(1)), row.group(2), row.group(3), row.group(4),
                            row.group(5), Integer.parseInt(row.group(6)), Arrays.stream(row.group(7).split(","))
                            .map(String::strip).toList()));
                }
                Matcher user = USER_ROW.matcher(line);
                if (user.matches()) {
                    USERS.add(new SpecUser(user.group(1), user.group(2), user.group(3)));
                }
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private final int port;
    private final Optional<String> selector;

    ShelfContract(int port, Optional<String> selector) {
        this.port = port;
        this.selector = selector;
    }

    /**
     * TEST-CONDITION-SHELF-01: every implemented endpoint behaves as its documented contract.
     * That is all 25 seed books field by field with two-decimal prices, the list of books in id order
     * with its counters and INVALID_PAGINATION, INVALID_ID and BOOK_NOT_FOUND in the error shape, tokens
     * for the three users with role and expiresIn 3600, INVALID_CREDENTIALS, and reset answering 204 and
     * restoring the seed. The admin token, fetched exactly as academy-junit's systemUnderTest spec fetches it,
     * works against this Shelf. Every write to a book needs the admin's token, a created book's
     * Location is an absolute URL on this port, and a deleted book is gone until a reset. A
     * signed-in reader places orders priced and stocked as the spec's rules say, and reads them back; no
     * other reader sees them.
     */
    static void assertTheCorrectBuild(int port) throws Exception {
        ShelfContract contract = new ShelfContract(port, Optional.empty());
        String adminToken = contract.adminToken();

        contract.assertSeedServed();
        contract.assertSeedListed();
        contract.assertInvalidPaginationRefused();
        contract.assertInvalidIdsRefused();
        contract.assertMissingBooksNotFound();
        runInOrder(contract.tokenChecks());
        contract.assertBadCredentialsRefused();
        contract.assertTokenWorks(adminToken);
        contract.assertWritesNeedAnAdmin();
        contract.assertCreates();
        contract.assertReplaces();
        contract.assertIdsStartAgainAfterAReset();
        contract.assertUpdates();
        contract.assertDeletes();
        contract.assertASecondDeleteIsNotFound();
        contract.assertADeletedBookIsNotFound();
        contract.assertSeedListed();
        contract.assertResetRestoresADeletedBook();
        runInOrder(contract.resetChecks(Set.of()));
        runInOrder(contract.invalidOrderChecks());
        runInOrder(contract.outOfStockChecks());
        runInOrder(contract.orderPlacingChecks());
        runInOrder(contract.orderReadingChecks());
    }

    /**
     * The admin's own valid token, sent as the whole Authorization value without the "Bearer "
     * scheme, is not a token: the write answers 401 UNAUTHENTICATED.
     */
    static void assertATokenWithoutBearerIsUnauthenticated(int port) throws Exception {
        ShelfContract contract = new ShelfContract(port, Optional.empty());
        String adminToken = contract.adminToken();

        assertError(contract.write("POST", "/shelf/books", NEW_BOOK, Optional.of(adminToken)), 401, "UNAUTHENTICATED");
    }

    /** TEST-CONDITION-SHELF-02: a planted bug changes exactly the behavior the planted-bug catalog documents. */
    static void assertThePlantedBug(int port, PlantedBug bug) throws Exception {
        ShelfContract contract = new ShelfContract(port, Optional.of(bug.id()));
        Set<Long> changedBooks = changedBooks(bug);
        String adminToken = contract.adminToken();

        contract.assertSeedServedExcept(changedBooks);
        if (!changesTheBooksPage(bug)) {
            contract.assertSeedListed();
            contract.assertInvalidPaginationRefused();
        }
        contract.assertInvalidIdsRefused();
        if (!changesMissingBooks(bug)) {
            contract.assertMissingBooksNotFound();
        }
        runInOrder(contract.tokenChecks());
        contract.assertBadCredentialsRefused();
        contract.assertTokenWorks(adminToken);
        if (!changesWhoMayWrite(bug)) {
            contract.assertWritesNeedAnAdmin();
        }
        if (!changesWhatIsWritten(bug)) {
            // One block: book 26 is created in the first check and deleted at the end.
            contract.assertCreates();
            contract.assertReplaces();
            contract.assertIdsStartAgainAfterAReset();
            contract.assertUpdates();
            contract.assertDeletes();
            contract.assertASecondDeleteIsNotFound();
            if (!changesMissingBooks(bug)) {
                contract.assertADeletedBookIsNotFound();
            }
        }
        if (!changesTheBooksPage(bug)) {
            contract.assertSeedListed();
        }
        contract.assertResetRestoresADeletedBook();
        runInOrder(contract.resetChecks(changedBooks));
        // No planted bug changes how an invalid order is refused.
        runInOrder(contract.invalidOrderChecks());
        if (!changesTheStockRules(bug)) {
            runInOrder(contract.outOfStockChecks());
        }
        if (!changesHowOrdersArePlaced(bug)) {
            runInOrder(contract.orderPlacingChecks());
        }
        if (!changesHowOrdersAreRead(bug)) {
            runInOrder(contract.orderReadingChecks());
        }

        runInOrder(contract.documentedChangeChecks(bug));

        // A documented change may write; the next bug's checks start from the seed.
        runInOrder(contract.resetChecks(changedBooks));
    }

    /** TEST-CONDITION-SHELF-03: an unknown bug ID gets 400 on every Shelf path, never the bug-free Shelf. */
    static void assertAnUnknownBugIsRefused(int port) throws Exception {
        ShelfContract contract = new ShelfContract(port, Optional.of(NO_SUCH_BUG_ID));

        runInOrder(contract.unknownBugChecks());
    }

    // One request to each Shelf path; none of them changes the Shelf, so their order does not matter.
    private List<Check> unknownBugChecks() {
        return List.of(
                () -> assertUnknownBugRefused(get("/shelf/books", null)),
                () -> assertUnknownBugRefused(get("/shelf/books/1", null)),
                () -> assertUnknownBugRefused(get("/shelf/books/9999", null)),
                () -> assertUnknownBugRefused(
                        get("/shelf/bugs?item=rest-assured/01-first-request/exercise-1", null)),
                () -> assertUnknownBugRefused(post("/shelf/reset", null)),
                () -> assertUnknownBugRefused(post("/shelf/auth/token",
                        "{\"username\":\"admin\",\"password\":\"admin-pass\"}")),
                () -> assertUnknownBugRefused(write("POST", "/shelf/books", NEW_BOOK, Optional.empty())),
                () -> assertUnknownBugRefused(write("PUT", "/shelf/books/1", NEW_BOOK, Optional.empty())),
                () -> assertUnknownBugRefused(write("PATCH", "/shelf/books/1", PATCH, Optional.empty())),
                () -> assertUnknownBugRefused(write("DELETE", "/shelf/books/1", "", Optional.empty())),
                () -> assertUnknownBugRefused(write("POST", "/shelf/orders", SPEC_ORDER, Optional.empty())),
                () -> assertUnknownBugRefused(get("/shelf/orders", null)),
                () -> assertUnknownBugRefused(get("/shelf/orders/1", null)));
    }

    private static void assertUnknownBugRefused(HttpResponse<String> response) {
        assertError(response, 400, "UNKNOWN_BUG");
        assertThat(response.body()).as("body of %s %s names the unknown bug", response.request().method(),
                response.request().uri().getPath()).contains(NO_SUCH_BUG_ID);
    }

    /**
     * The seed books a bug changes on purpose. Book 1 changes under the book bugs of lesson 01 and the pair bugs
     * of lesson 08, book 3 under lesson 02's.
     */
    static Set<Long> changedBooks(PlantedBug bug) {
        if (bug == PlantedBug.LESSON_01_BOOK_GET_500 || bug == PlantedBug.LESSON_01_BOOK_GET_TEXT_PLAIN
                || bug.item().equals("rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1")) {
            return BOOK_ONE;
        }
        return bug.item().startsWith("rest-assured/02-response-bodies/") ? BOOK_THREE : Set.of();
    }

    /** Whether the bug changes the answer for a book that does not exist: the exercise bugs of lesson 01. */
    static boolean changesMissingBooks(PlantedBug bug) {
        return bug.item().equals("rest-assured/01-first-request/exercise-1");
    }

    /** Whether the bug changes GET /shelf/books: the bugs of lesson 03 and the exercise bugs of lesson 08's schemas. */
    static boolean changesTheBooksPage(PlantedBug bug) {
        return bug.item().startsWith("rest-assured/03-collections-and-pagination/")
                || bug.item().equals("rest-assured/08-maintainable-suites-and-final-project/exercise-1");
    }

    /** Whether the bug changes who may write a book: the bugs of lesson 07. */
    static boolean changesWhoMayWrite(PlantedBug bug) {
        return bug.item().startsWith("rest-assured/07-authentication-and-authorization/");
    }

    /** Whether the bug changes what a write stores or answers: the bugs of lessons 04 and 06. */
    static boolean changesWhatIsWritten(PlantedBug bug) {
        return bug.item().startsWith("rest-assured/04-creating-resources/")
                || bug.item().startsWith("rest-assured/06-updates-deletes-and-isolation/");
    }

    /** Whether the bug changes how an order's stock is checked or lowered: lesson 08's stock bugs. */
    static boolean changesTheStockRules(PlantedBug bug) {
        return bug.item().equals("rest-assured/08-maintainable-suites-and-final-project/exercise-3");
    }

    /** Whether the bug changes what a placed order answers or does: lesson 08's pricing and stock bugs. */
    static boolean changesHowOrdersArePlaced(PlantedBug bug) {
        return bug.item().equals("rest-assured/08-maintainable-suites-and-final-project/exercise-2")
                || changesTheStockRules(bug);
    }

    /** Whether the bug changes what reading an order answers: lesson 08's pricing bugs and its access bugs. */
    static boolean changesHowOrdersAreRead(PlantedBug bug) {
        return bug.item().equals("rest-assured/08-maintainable-suites-and-final-project/exercise-2")
                || bug.item().equals("rest-assured/08-maintainable-suites-and-final-project/exercise-4");
    }

    // One check against the Shelf: one request and what it answers, or a step that sets the Shelf up.
    @FunctionalInterface
    private interface Check {
        void run() throws Exception;
    }

    // The checks share one Shelf, so each one starts from the state the check before it left.
    private static void runInOrder(List<Check> checks) throws Exception {
        for (Check check : checks) {
            check.run();
        }
    }

    @SafeVarargs
    private static List<Check> concat(List<Check>... groups) {
        return Arrays.stream(groups).flatMap(List::stream).toList();
    }

    // The "What the bug does" column of the planted-bug catalog, as checks run in order. A switch expression, so a
    // bug without its documented change does not compile.
    private List<Check> documentedChangeChecks(PlantedBug bug) throws Exception {
        return switch (bug) {
            case LESSON_01_BOOK_GET_500 -> List.of(() -> assertError(get("/shelf/books/1", null), 500,
                    "INTERNAL_ERROR"));
            case LESSON_01_BOOK_GET_TEXT_PLAIN -> List.of(this::assertBookOneIsPlainText);
            case LESSON_01_MISSING_200_EMPTY -> List.of(this::assertMissingBooksAreEmptyObjects);
            case LESSON_01_MISSING_500 -> List.of(() -> assertMissingBooksAnswer(500, "INTERNAL_ERROR"));
            case LESSON_01_MISSING_204 -> List.of(this::assertMissingBooksHaveNoContent);
            case LESSON_01_HIDDEN_BUG_1 -> List.of(() -> assertMissingBooksAnswer(400, "INVALID_ID"));
            case LESSON_02_BAD_AND_GOOD_EXAMPLE_WRONG_TITLE -> List.of(() -> assertBookDiffersOnlyIn(3, "title",
                    StringNode.valueOf(seed(4).title())));
            case LESSON_02_BAD_AND_GOOD_EXAMPLE_AUTHOR_EMPTY -> List.of(() -> assertBookDiffersOnlyIn(3, "author",
                    StringNode.valueOf("")));
            case LESSON_02_ISBN_DROPPED -> List.of(() -> assertBookDiffersOnlyIn(3, "isbn", MissingNode.getInstance()));
            case LESSON_02_STOCK_AS_STRING -> List.of(() -> assertBookDiffersOnlyIn(3, "stock",
                    StringNode.valueOf(String.valueOf(seed(3).stock()))));
            case LESSON_02_AUTHOR_FROM_OTHER_BOOK -> List.of(() -> assertBookDiffersOnlyIn(3, "author",
                    StringNode.valueOf(seed(4).author())));
            case LESSON_02_HIDDEN_BUG_1 -> List.of(() -> assertBookDiffersOnlyIn(3, "title",
                    StringNode.valueOf(seed(3).title() + " ")));
            case LESSON_03_BAD_AND_GOOD_EXAMPLE_FILTER_IGNORED -> List.of(() -> assertPage(
                    "?author=" + MIRA_IVANOVA_QUERY, idsOfSeed(1, 10), 1, 10, SEED.size(), 3));
            case LESSON_03_BAD_AND_GOOD_EXAMPLE_FILTER_DROPS_LAST_MATCH -> List.of(this::assertFilterLosesItsLastMatch);
            case LESSON_03_PAGE_OFF_BY_ONE -> List.of(() -> assertPage("?page=4&size=7", idsOfSeed(21, 25), 4, 7,
                    SEED.size(), 4));
            case LESSON_03_LAST_PAGE_DROPPED -> List.of(() -> assertPage("?page=4&size=7", List.of(), 4, 7,
                    SEED.size(), 3));
            case LESSON_03_TOTAL_IS_PAGE_COUNT -> List.of(() -> assertPage("?page=4&size=7", idsOfSeed(22, 25), 4, 7,
                    4, 4));
            case LESSON_03_HIDDEN_BUG_1 -> List.of(() -> assertPage("?page=4&size=7", List.of(), 4, 10,
                    SEED.size(), 3));
            case LESSON_04_BAD_AND_GOOD_EXAMPLE_NOT_PERSISTED -> List.of(this::assertCreatedButNotStored);
            case LESSON_04_BAD_AND_GOOD_EXAMPLE_TAGS_DROPPED -> List.of(() -> assertCreated(201, 26,
                    NEW_BOOK_AS_STORED.replace("[\"contracts\"]", "[]")));
            case LESSON_04_LOCATION_WRONG_ID -> List.of(() -> assertCreated(201, 25, NEW_BOOK_AS_STORED));
            case LESSON_04_TITLE_TRUNCATED -> List.of(() -> assertCreated(201, 26,
                    NEW_BOOK_AS_STORED.replace("Contract Tests in Practice", "Contract Tests in Pr")));
            case LESSON_04_PRICE_ROUNDED -> List.of(() -> assertCreated(201, 26,
                    NEW_BOOK_AS_STORED.replace("12.50", "13.00")));
            case LESSON_04_HIDDEN_BUG_1 -> List.of(() -> assertCreated(200, 26, NEW_BOOK_AS_STORED));
            case LESSON_05_BAD_AND_GOOD_EXAMPLE_PRICE_ZERO_ACCEPTED -> List.of(() -> assertCreateAnswers(
                    NEW_BOOK.replace("12.5", "0.00"), 201));
            case LESSON_05_BAD_AND_GOOD_EXAMPLE_PRICE_MAX_EXCLUSIVE -> List.of(() -> assertCreateAnswers(
                    NEW_BOOK.replace("12.5", "9999.99"), 400));
            case LESSON_05_TITLE_MAX_OFF_BY_ONE -> List.of(() -> assertCreateAnswers(
                    newBookTitled("A".repeat(121)), 201));
            case LESSON_05_TITLE_EMPTY_ACCEPTED -> List.of(() -> assertCreateAnswers(newBookTitled(""), 201));
            case LESSON_05_TITLE_MAX_EXCLUSIVE -> List.of(() -> assertCreateAnswers(
                    newBookTitled("A".repeat(120)), 400));
            case LESSON_05_HIDDEN_BUG_1 -> List.of(() -> assertCreateAnswers(newBookTitled("   "), 201));
            case LESSON_06_BAD_AND_GOOD_EXAMPLE_SOFT_DELETE ->
                    List.of(() -> assertDeleteOfBook25Leaves(Set.of(24L, 25L)));
            case LESSON_06_BAD_AND_GOOD_EXAMPLE_DELETE_WRONG_ID ->
                    List.of(() -> assertDeleteOfBook25Leaves(Set.of(25L)));
            case LESSON_06_PATCH_AS_PUT -> List.of(() -> assertPatchOfBookTwo("{\"stock\":0}", book -> {
                List.of("title", "author", "isbn", "price", "tags").forEach(book::putNull);
                book.put("stock", 0);
            }));
            case LESSON_06_PATCH_NOT_SAVED -> List.of(this::assertPatchOfBookTwoIsAnsweredButNotStored);
            case LESSON_06_PATCH_IGNORES_ZERO -> List.of(() -> assertPatchOfBookTwo("{\"stock\":0}",
                    book -> book.put("stock", seed(2).stock())));
            case LESSON_06_PATCH_TAGS_APPENDED -> List.of(() -> assertPatchOfBookTwo("{\"tags\":[\"sent\"]}",
                    book -> ((ArrayNode) book.get("tags")).add("sent")));
            case LESSON_06_HIDDEN_BUG_1 -> List.of(() -> assertPatchOfBookTwo("{\"stock\":0}", book -> {
                book.put("stock", 0);
                book.putArray("tags");
            }));
            case LESSON_07_BAD_AND_GOOD_EXAMPLE_READER_CAN_DELETE -> bookTwoDeletedChecks(bearer(readerToken()));
            case LESSON_07_BAD_AND_GOOD_EXAMPLE_ANONYMOUS_CAN_DELETE -> bookTwoDeletedChecks(Optional.empty());
            case LESSON_07_READER_CAN_CREATE -> newBookStoredChecks(bearer(readerToken()));
            case LESSON_07_ANONYMOUS_GETS_403 -> List.of(() -> assertError(write("POST", "/shelf/books", NEW_BOOK,
                    Optional.empty()), 403, "FORBIDDEN"));
            case LESSON_07_INVALID_TOKEN_GETS_403 -> List.of(() -> assertError(write("POST", "/shelf/books", NEW_BOOK,
                    bearer("not-issued")), 403, "FORBIDDEN"));
            case LESSON_07_HIDDEN_BUG_1 -> newBookStoredChecks(Optional.empty());
            case LESSON_08_BAD_AND_GOOD_EXAMPLE_PRICE_AS_STRING -> List.of(() -> assertBookDiffersOnlyIn(1, "price",
                    StringNode.valueOf(seed(1).price())));
            case LESSON_08_BAD_AND_GOOD_EXAMPLE_ID_MISSING -> List.of(() -> assertBookDiffersOnlyIn(1, "id",
                    MissingNode.getInstance()));
            case LESSON_08_TOTAL_AS_STRING -> List.of(this::assertSeedListedWithTheTotalAsAString);
            case LESSON_08_ITEM_MISSING_ISBN -> List.of(this::assertSeedListedWithoutTheThirdIsbn);
            case LESSON_08_TAGS_NULL -> List.of(this::assertSeedListedWithNullTags);
            case LESSON_08_HIDDEN_BUG_1 -> List.of(this::assertSeedListedWithHyphenatedIsbns);
            // Each lesson 08 order bug is checked on the reader's orders after a reset, with its documented change,
            // then with the order checks it leaves alone that assertThePlantedBug skipped for its whole item, run
            // with this bug's answer to the spec's example order.
            case LESSON_08_HIDDEN_BUG_2 -> subtotalOfExactly50Checks();
            case LESSON_08_HIDDEN_BUG_3 -> oneCopyPerLineChecks();
            case LESSON_08_HIDDEN_BUG_4 -> discountCutChecks();
            case LESSON_08_HIDDEN_BUG_5 -> firstLineOnlyChecks();
            case LESSON_08_HIDDEN_BUG_6 -> noStockLoweredChecks();
            case LESSON_08_HIDDEN_BUG_7 -> orderBeyondTheStockPlacedChecks();
            case LESSON_08_HIDDEN_BUG_8 -> stockLoweredTwiceChecks();
            case LESSON_08_HIDDEN_BUG_9 -> refusedOrderLowersTheBooksThatFitChecks();
            case LESSON_08_HIDDEN_BUG_14 -> ownersReadLowersTheStockAgainChecks();
            case LESSON_08_HIDDEN_BUG_10 -> anotherReaderReadsTheOrderChecks();
            case LESSON_08_HIDDEN_BUG_11 -> anotherReaderForbiddenChecks();
            case LESSON_08_HIDDEN_BUG_12 -> noOrdersWithoutATokenChecks();
            case LESSON_08_HIDDEN_BUG_13 -> everyOrderListedChecks();
        };
    }

    private void assertBookOneIsPlainText() throws Exception {
        HttpResponse<String> response = get("/shelf/books/1", null);

        assertThat(response.statusCode()).as("status of book 1").isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).as("Content-Type of book 1").get().asString()
                .startsWith("text/plain");
        assertBookBody(response.body(), SEED.getFirst());
    }

    private void assertMissingBooksAreEmptyObjects() throws Exception {
        for (String missing : MISSING_IDS) {
            HttpResponse<String> response = get("/shelf/books/" + missing, null);

            assertThat(response.statusCode()).as("book %s", missing).isEqualTo(200);
            assertThat(response.headers().firstValue("Content-Type")).as("Content-Type of book %s", missing).get()
                    .asString().startsWith("application/json");
            assertThat(response.body()).as("body of book %s", missing).isEqualTo("{}");
        }
    }

    private void assertMissingBooksAnswer(int status, String code) throws Exception {
        for (String missing : MISSING_IDS) {
            assertError(get("/shelf/books/" + missing, null), status, code);
        }
    }

    private void assertMissingBooksHaveNoContent() throws Exception {
        for (String missing : MISSING_IDS) {
            HttpResponse<String> response = get("/shelf/books/" + missing, null);

            assertThat(response.statusCode()).as("book %s", missing).isEqualTo(204);
            assertThat(response.body()).as("body of book %s", missing).isEmpty();
        }
    }

    private void assertFilterLosesItsLastMatch() throws Exception {
        List<Long> matches = idsByAuthor("Mira Ivanova");
        assertPage("?author=" + MIRA_IVANOVA_QUERY, matches.subList(0, matches.size() - 1), 1, 10,
                matches.size() - 1, 1);
    }

    // DELETE /shelf/books/25 as the admin answers 204, and of books 24 and 25 only these are still read.
    private void assertDeleteOfBook25Leaves(Set<Long> present) throws Exception {
        HttpResponse<String> deleted = write("DELETE", "/shelf/books/25", "", bearer(adminToken()));
        assertThat(deleted.statusCode()).as("status of DELETE /shelf/books/25").isEqualTo(204);
        for (long id : List.of(24L, 25L)) {
            assertThat(get("/shelf/books/" + id, null).statusCode()).as("status of book %d", id)
                    .isEqualTo(present.contains(id) ? 200 : 404);
        }
    }

    // PATCH of book 2 as the admin answers book 2 changed as given, and GET of book 2 reads the same.
    private void assertPatchOfBookTwo(String body, Consumer<ObjectNode> change) throws Exception {
        ObjectNode expected = (ObjectNode) JSON.readTree(get("/shelf/books/2", null).body());
        change.accept(expected);
        HttpResponse<String> patched = write("PATCH", "/shelf/books/2", body, bearer(adminToken()));
        assertThat(patched.statusCode()).as("status of PATCH /shelf/books/2").isEqualTo(200);
        assertThat(JSON.readTree(patched.body())).as("the answer to PATCH /shelf/books/2").isEqualTo(expected);
        assertThat(JSON.readTree(get("/shelf/books/2", null).body())).as("book 2 read back").isEqualTo(expected);
    }

    private void assertPatchOfBookTwoIsAnsweredButNotStored() throws Exception {
        JsonNode before = JSON.readTree(get("/shelf/books/2", null).body());
        HttpResponse<String> patched = write("PATCH", "/shelf/books/2", "{\"stock\":0}", bearer(adminToken()));
        assertThat(JSON.readTree(patched.body()).get("stock").intValue()).as("stock in the answer").isZero();
        assertThat(JSON.readTree(get("/shelf/books/2", null).body())).as("book 2 read back").isEqualTo(before);
    }

    private static String newBookTitled(String title) {
        return NEW_BOOK.replace("Contract Tests in Practice", title);
    }

    private void assertCreateAnswers(String body, int status) throws Exception {
        HttpResponse<String> created = write("POST", "/shelf/books", body, bearer(adminToken()));
        assertThat(created.statusCode()).as("status of POST /shelf/books with %s", body).isEqualTo(status);
    }

    // The create of NEW_BOOK is answered as assertNewBookAnswered says, and book 26 is read as stored.
    private void assertCreated(int status, long located, String storedWithoutId) throws Exception {
        assertNewBookAnswered(status, located);
        HttpResponse<String> read = get("/shelf/books/26", null);
        assertThat(read.statusCode()).as("status of GET /shelf/books/26").isEqualTo(200);
        assertThat(JSON.readTree(read.body())).as("the stored book")
                .isEqualTo(JSON.readTree("{\"id\":26," + storedWithoutId.substring(1)));
    }

    private List<Check> bookTwoDeletedChecks(Optional<String> authorization) {
        return List.of(
                () -> assertThat(write("DELETE", "/shelf/books/2", "", authorization).statusCode())
                        .as("status of DELETE /shelf/books/2").isEqualTo(204),
                () -> assertError(get("/shelf/books/2", null), 404, "BOOK_NOT_FOUND"));
    }

    private List<Check> newBookStoredChecks(Optional<String> authorization) {
        return List.of(
                () -> assertThat(write("POST", "/shelf/books", NEW_BOOK, authorization).statusCode())
                        .as("status of POST /shelf/books").isEqualTo(201),
                () -> assertThat(get("/shelf/books/26", null).statusCode())
                        .as("status of GET /shelf/books/26 after the create").isEqualTo(200));
    }

    private void assertSeedListedWithTheTotalAsAString() throws Exception {
        HttpResponse<String> response = fetchSeedPage();

        assertListedAsJson(response);
        ObjectNode page = (ObjectNode) JSON.readTree(response.body());
        assertThat(page.path("total")).as("total of the list")
                .isEqualTo(StringNode.valueOf(String.valueOf(SEED.size())));
        assertSeedPage(page.deepCopy().put("total", SEED.size()));
    }

    private void assertSeedListedWithoutTheThirdIsbn() throws Exception {
        HttpResponse<String> response = fetchSeedPage();

        assertListedAsJson(response);
        ObjectNode page = (ObjectNode) JSON.readTree(response.body());
        assertOneBookPerSeedRow(page);
        JsonNode books = page.path("items");
        for (int index = 0; index < books.size(); index++) {
            assertThat(books.get(index).has("isbn")).as("an isbn in item %d", index).isEqualTo(index != 2);
        }
        assertSeedPage(withEachBookRestored(page,
                (book, row) -> book.putIfAbsent("isbn", StringNode.valueOf(row.isbn()))));
    }

    private void assertSeedListedWithNullTags() throws Exception {
        HttpResponse<String> response = fetchSeedPage();

        assertListedAsJson(response);
        ObjectNode page = (ObjectNode) JSON.readTree(response.body());
        assertOneBookPerSeedRow(page);
        JsonNode books = page.path("items");
        for (int index = 0; index < books.size(); index++) {
            assertThat(books.get(index).path("tags").isNull()).as("tags of item %d are null", index).isTrue();
        }
        assertSeedPage(withEachBookRestored(page, (book, row) -> row.tags().forEach(book.putArray("tags")::add)));
    }

    // The catalog names no format for the hyphens, so book 1's whole value pins the one this Shelf writes.
    private void assertSeedListedWithHyphenatedIsbns() throws Exception {
        HttpResponse<String> response = fetchSeedPage();

        assertListedAsJson(response);
        ObjectNode page = (ObjectNode) JSON.readTree(response.body());
        assertOneBookPerSeedRow(page);
        JsonNode books = page.path("items");
        assertThat(books.get(0).path("isbn")).as("isbn of book 1").isEqualTo(StringNode.valueOf("978-0-00-000000-1"));
        for (int index = 0; index < books.size(); index++) {
            SeedRow row = SEED.get(index);
            JsonNode isbn = books.get(index).path("isbn");
            assertThat(isbn.isString()).as("isbn of book %d is a string", row.id()).isTrue();
            assertThat(isbn.stringValue()).as("isbn of book %d", row.id()).contains("-");
            assertThat(isbn.stringValue().replace("-", "")).as("digits of the isbn of book %d", row.id())
                    .isEqualTo(row.isbn());
        }
        assertSeedPage(withEachBookRestored(page, (book, row) -> book.put("isbn", row.isbn())));
    }

    private static void assertOneBookPerSeedRow(JsonNode page) {
        assertThat(page.path("items").size()).as("items on the page").isEqualTo(SEED.size());
    }

    // A copy of the listed page with the bug's change taken back from each book, so the rest of the page can be
    // checked as the bug-free Shelf lists the seed, as assertBookDiffersOnlyIn checks a book.
    private static ObjectNode withEachBookRestored(ObjectNode page, BiConsumer<ObjectNode, SeedRow> restore) {
        ObjectNode restored = page.deepCopy();
        JsonNode books = restored.path("items");
        for (int index = 0; index < books.size(); index++) {
            restore.accept((ObjectNode) books.get(index), SEED.get(index));
        }
        return restored;
    }

    private List<Check> subtotalOfExactly50Checks() {
        return concat(placedOrderChecks(lines(orderLine(18, 4)),
                placedOrder(placedLine(18, 4, "50.00"), "50.00", "0.00", "50.00")),
                orderPlacingChecks(), orderReadingChecks());
    }

    private List<Check> oneCopyPerLineChecks() {
        String specOrderAsOneCopy = placedOrder(placedLine(7, 5, "11.15"), "11.15", "0.00", "11.15");
        return concat(placedOrderChecks(lines(orderLine(4, 2)),
                placedOrder(placedLine(4, 2, "9.99"), "9.99", "0.00", "9.99")),
                orderPlacingChecks(specOrderAsOneCopy, seed(7).stock() - 5), orderReadingChecks(specOrderAsOneCopy));
    }

    private List<Check> discountCutChecks() {
        String specOrderCut = SPEC_ORDER_AS_PLACED
                .replace("\"discount\":5.58,\"total\":50.17", "\"discount\":5.57,\"total\":50.18");
        return concat(orderPlacingChecks(specOrderCut, seed(7).stock() - 5), orderReadingChecks(specOrderCut));
    }

    private List<Check> firstLineOnlyChecks() {
        return concat(placedOrderChecks(lines(orderLine(4, 1), orderLine(7, 1)),
                placedOrder(placedLine(4, 1, "9.99") + "," + placedLine(7, 1, "11.15"), "9.99", "0.00", "9.99")),
                orderPlacingChecks(), orderReadingChecks());
    }

    private List<Check> noStockLoweredChecks() {
        return concat(orderPlacingChecks(SPEC_ORDER_AS_PLACED, seed(7).stock()), outOfStockChecks());
    }

    // orderPlacingChecks first sends an order beyond the stock, which lesson-08-hidden-bug-7 places, so
    // lesson-08-hidden-bug-7's check of placing is its documented change alone.
    private List<Check> orderBeyondTheStockPlacedChecks() {
        return concat(placedAfterAResetChecks(lines(orderLine(5, 2)),
                placedOrder(placedLine(5, 2, "50.00"), "50.00", "5.00", "45.00")),
                List.of(() -> assertStockOf(5, seed(5).stock() - 2, "the order")));
    }

    private List<Check> stockLoweredTwiceChecks() {
        return concat(orderPlacingChecks(SPEC_ORDER_AS_PLACED, seed(7).stock() - 2 * 5), outOfStockChecks());
    }

    private List<Check> refusedOrderLowersTheBooksThatFitChecks() {
        return concat(List.of(
                this::assertAResetAnswersNoContent,
                () -> assertRefusedAsOutOfStock(lines(orderLine(4, 1), orderLine(2, seed(2).stock() + 1))),
                () -> assertStockOf(4, seed(4).stock() - 1, "the refused order"),
                () -> assertBookServed(seed(2))),
                outOfStockChecks(), orderPlacingChecks());
    }

    private List<Check> ownersReadLowersTheStockAgainChecks() {
        int stock = seed(7).stock();
        return concat(List.of(
                this::placeTheSpecOrderAfterAReset,
                () -> assertStockOf(7, stock - 5, "the order"),
                () -> assertJson(get("/shelf/orders/1", readerToken()), "GET /shelf/orders/1 as the reader",
                        SPEC_ORDER_AS_PLACED),
                () -> assertStockOf(7, stock - 2 * 5, "the order and one read by its owner"),
                () -> assertJson(get("/shelf/orders/1", readerToken()), "GET /shelf/orders/1 as the reader again",
                        SPEC_ORDER_AS_PLACED),
                () -> assertStockOf(7, stock - 3 * 5, "the order and two reads by its owner"),
                () -> assertJson(get("/shelf/orders/1", adminToken()), "GET /shelf/orders/1 as an admin",
                        SPEC_ORDER_AS_PLACED),
                () -> assertStockOf(7, stock - 3 * 5, "two reads by its owner and one by an admin")),
                orderPlacingChecks(), outOfStockChecks());
    }

    private List<Check> anotherReaderReadsTheOrderChecks() {
        return concat(List.of(
                this::placeTheSpecOrderAfterAReset,
                () -> assertJson(get("/shelf/orders/1", otherReaderToken()), "GET /shelf/orders/1 as another reader",
                        SPEC_ORDER_AS_PLACED),
                () -> assertError(get("/shelf/orders/999", otherReaderToken()), 404, "ORDER_NOT_FOUND")),
                ordersOfEachUserChecks(SPEC_ORDER_AS_PLACED), orderOneReadByIdChecks(SPEC_ORDER_AS_PLACED));
    }

    private List<Check> anotherReaderForbiddenChecks() {
        return concat(List.of(
                this::placeTheSpecOrderAfterAReset,
                () -> assertError(get("/shelf/orders/1", otherReaderToken()), 403, "FORBIDDEN"),
                () -> assertError(get("/shelf/orders/999", otherReaderToken()), 404, "ORDER_NOT_FOUND")),
                ordersOfEachUserChecks(SPEC_ORDER_AS_PLACED), orderOneReadByIdChecks(SPEC_ORDER_AS_PLACED));
    }

    private List<Check> noOrdersWithoutATokenChecks() {
        return concat(List.of(
                this::placeTheSpecOrderAfterAReset,
                () -> assertJson(get("/shelf/orders", null), "GET /shelf/orders without a token", "[]"),
                () -> assertError(get("/shelf/orders", "not-issued"), 401, "UNAUTHENTICATED"),
                () -> assertJson(get("/shelf/orders", readerToken()), "GET /shelf/orders as the reader",
                        "[" + SPEC_ORDER_AS_PLACED + "]"),
                () -> assertJson(get("/shelf/orders", adminToken()), "GET /shelf/orders as an admin", "[]"),
                () -> assertJson(get("/shelf/orders", otherReaderToken()), "GET /shelf/orders as another reader",
                        "[]")),
                oneOrderChecks(SPEC_ORDER_AS_PLACED));
    }

    private List<Check> everyOrderListedChecks() {
        String second = SPEC_ORDER_AS_PLACED.replace("{\"id\":1,\"owner\":\"reader\"",
                "{\"id\":2,\"owner\":\"" + nthUserWith("READER", 1).username() + "\"");
        String both = "[" + SPEC_ORDER_AS_PLACED + "," + second + "]";
        return concat(List.of(
                this::placeTheSpecOrderAfterAReset,
                () -> assertThat(write("POST", "/shelf/orders", SPEC_ORDER, bearer(otherReaderToken())).statusCode())
                        .as("status of the other reader's order").isEqualTo(201),
                () -> assertJson(get("/shelf/orders", readerToken()), "GET /shelf/orders as the reader", both),
                () -> assertJson(get("/shelf/orders", otherReaderToken()), "GET /shelf/orders as another reader", both),
                () -> assertJson(get("/shelf/orders", adminToken()), "GET /shelf/orders as an admin", both),
                () -> assertError(get("/shelf/orders", null), 401, "UNAUTHENTICATED")),
                oneOrderChecks(SPEC_ORDER_AS_PLACED));
    }

    private List<Check> placedOrderChecks(String order, String answer) {
        List<Check> checks = new ArrayList<>(placedAfterAResetChecks(order, answer));
        for (JsonNode line : JSON.readTree(answer).get("lines")) {
            long book = line.get("bookId").longValue();
            int quantity = line.get("quantity").intValue();
            checks.add(() -> assertStockOf(book, seed(book).stock() - quantity, "the order"));
        }
        return checks;
    }

    private List<Check> placedAfterAResetChecks(String order, String answer) {
        return List.of(
                this::assertAResetAnswersNoContent,
                () -> assertPlacedAsOrderOne(order, answer, "after a reset"),
                () -> assertJson(get("/shelf/orders/1", readerToken()), "GET /shelf/orders/1 as the reader", answer),
                () -> assertJson(get("/shelf/orders", readerToken()), "GET /shelf/orders as the reader",
                        "[" + answer + "]"),
                () -> assertError(get("/shelf/orders/1", otherReaderToken()), 404, "ORDER_NOT_FOUND"));
    }

    private static String orderLine(long bookId, int quantity) {
        return "{\"bookId\":" + bookId + ",\"quantity\":" + quantity + "}";
    }

    private static String placedLine(long bookId, int quantity, String lineTotal) {
        return "{\"bookId\":" + bookId + ",\"quantity\":" + quantity + ",\"unitPrice\":" + seed(bookId).price()
                + ",\"lineTotal\":" + lineTotal + "}";
    }

    private static String placedOrder(String lines, String subtotal, String discount, String total) {
        return "{\"id\":1,\"owner\":\"reader\",\"lines\":[" + lines + "],\"subtotal\":" + subtotal + ",\"discount\":"
                + discount + ",\"total\":" + total + ",\"status\":\"PLACED\"}";
    }

    // The create of NEW_BOOK is answered with 201 and book 26, but book 26 is not found.
    private void assertCreatedButNotStored() throws Exception {
        assertNewBookAnswered(201, 26);
        assertError(get("/shelf/books/26", null), 404, "BOOK_NOT_FOUND");
    }

    // POST NEW_BOOK as the admin answers this status, NEW_BOOK as stored and a Location naming this id.
    private void assertNewBookAnswered(int status, long located) throws Exception {
        HttpResponse<String> created = write("POST", "/shelf/books", NEW_BOOK, bearer(adminToken()));
        assertThat(created.statusCode()).as("status of POST /shelf/books").isEqualTo(status);
        assertThat(created.headers().firstValue("Location")).as("Location of the created book")
                .contains(uri("/shelf/books/" + located).toString());
        assertWrittenBook(created.body(), NEW_BOOK_AS_STORED, "12.50");
    }

    static List<Long> idsOfSeed(int first, int last) {
        return SEED.stream().map(SeedRow::id).filter(id -> id >= first && id <= last).toList();
    }

    static List<Long> idsByAuthor(String author) {
        return SEED.stream().filter(row -> row.author().equals(author)).map(SeedRow::id).toList();
    }

    /** GET /shelf/books with the query answers exactly these ids and these four counters. */
    void assertPage(String query, List<Long> ids, int page, int size, int total, int totalPages) throws Exception {
        HttpResponse<String> response = get("/shelf/books" + query, null);
        assertThat(response.statusCode()).as("GET /shelf/books%s", query).isEqualTo(200);
        JsonNode body = JSON.readTree(response.body());
        List<Long> served = new ArrayList<>();
        body.get("items").forEach(book -> served.add(book.get("id").longValue()));
        assertThat(served).as("ids of GET /shelf/books%s", query).isEqualTo(ids);
        assertThat(List.of(body.get("page").intValue(), body.get("size").intValue(), body.get("total").intValue(),
                body.get("totalPages").intValue())).as("page, size, total and totalPages of GET /shelf/books%s", query)
                .isEqualTo(List.of(page, size, total, totalPages));
    }

    static SeedRow seed(long id) {
        return SEED.get(Math.toIntExact(id) - 1);
    }

    /**
     * The book answers with {@code field} as {@code changed} and every other field as its seed row says.
     * A missing node stands for a field that is gone.
     */
    void assertBookDiffersOnlyIn(long id, String field, JsonNode changed) throws Exception {
        HttpResponse<String> response = get("/shelf/books/" + id, null);

        assertThat(response.statusCode()).as("book %d", id).isEqualTo(200);
        assertThat(JSON.readTree(response.body()).path(field)).as("%s of book %d", field, id).isEqualTo(changed);
        assertBookFields(((ObjectNode) JSON.readTree(response.body())).set(field, asSeeded(seed(id), field)),
                seed(id));
    }

    private static JsonNode asSeeded(SeedRow row, String field) {
        return switch (field) {
            case "id" -> LongNode.valueOf(row.id());
            case "price" -> DecimalNode.valueOf(new BigDecimal(row.price()));
            case "title" -> StringNode.valueOf(row.title());
            case "author" -> StringNode.valueOf(row.author());
            case "isbn" -> StringNode.valueOf(row.isbn());
            case "stock" -> IntNode.valueOf(row.stock());
            default -> throw new IllegalArgumentException("No planted bug changes the field " + field + " of a book.");
        };
    }

    void assertSeedServed() throws Exception {
        assertSeedServedExcept(Set.of());
    }

    /** Every seed book field by field, except the ones a planted bug changes on purpose. */
    void assertSeedServedExcept(Set<Long> changed) throws Exception {
        assertThat(SEED).as("seed rows read from the spec").hasSize(25);
        for (SeedRow row : SEED) {
            if (!changed.contains(row.id())) {
                assertBookServed(row);
            }
        }
    }

    void assertBookServed(SeedRow row) throws Exception {
        HttpResponse<String> response = get("/shelf/books/" + row.id(), null);

        assertThat(response.statusCode()).as("book %d", row.id()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).as("Content-Type of book %d", row.id()).get()
                .asString().startsWith("application/json");
        assertBookBody(response.body(), row);
    }

    static void assertBookBody(String body, SeedRow row) {
        assertBookFields(JSON.readTree(body), row);
        assertThat(body).as("price with exactly two decimals (FUNCTIONAL-REQUIREMENT-22)")
                .contains("\"price\":" + row.price() + ",");
    }

    static void assertBookFields(JsonNode book, SeedRow row) {
        assertThat(names(book)).as("field names of book %d", row.id())
                .isEqualTo(Set.of("id", "title", "author", "isbn", "price", "stock", "tags"));
        assertThat(book.get("id").longValue()).as("id of book %d", row.id()).isEqualTo(row.id());
        assertThat(book.get("title").stringValue()).as("title of book %d", row.id()).isEqualTo(row.title());
        assertThat(book.get("author").stringValue()).as("author of book %d", row.id()).isEqualTo(row.author());
        assertThat(book.get("isbn").stringValue()).as("isbn of book %d", row.id()).isEqualTo(row.isbn());
        assertThat(book.get("price").isNumber()).as("price is a JSON number").isTrue();
        assertThat(book.get("stock").intValue()).as("stock of book %d", row.id()).isEqualTo(row.stock());
        List<String> tags = new ArrayList<>();
        book.get("tags").forEach(tag -> tags.add(tag.stringValue()));
        assertThat(tags).as("tags of book %d", row.id()).isEqualTo(row.tags());
    }

    /** GET /shelf/books?size=50 is the whole seed on one page, in id order, with its four counters. */
    void assertSeedListed() throws Exception {
        HttpResponse<String> response = fetchSeedPage();

        assertListedAsJson(response);
        assertSeedPage(JSON.readTree(response.body()));
        for (SeedRow row : SEED) {
            assertThat(response.body())
                    .as("price of book %d with exactly two decimals (FUNCTIONAL-REQUIREMENT-22)", row.id())
                    .contains("\"isbn\":\"" + row.isbn() + "\",\"price\":" + row.price() + ",");
        }
    }

    private HttpResponse<String> fetchSeedPage() throws Exception {
        return get("/shelf/books?size=50", null);
    }

    private static void assertListedAsJson(HttpResponse<String> response) {
        assertThat(response.statusCode()).as("the list of books").isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).as("Content-Type of the list of books").get()
                .asString().startsWith("application/json");
    }

    private static void assertSeedPage(JsonNode page) {
        assertThat(names(page)).as("field names of the page of books")
                .isEqualTo(Set.of("items", "page", "size", "total", "totalPages"));
        assertThat(page.get("page").intValue()).as("page").isEqualTo(1);
        assertThat(page.get("size").intValue()).as("size").isEqualTo(50);
        assertThat(page.get("total").intValue()).as("total").isEqualTo(SEED.size());
        assertThat(page.get("totalPages").intValue()).as("totalPages").isEqualTo(1);
        assertThat(page.get("items").size()).as("items on the page").isEqualTo(SEED.size());
        for (int index = 0; index < SEED.size(); index++) {
            JsonNode book = page.get("items").get(index);
            SeedRow row = SEED.get(index);
            assertBookFields(book, row);
            assertThat(book.get("price").decimalValue()).as("price of book %d", row.id())
                    .isEqualByComparingTo(row.price());
        }
    }

    void assertInvalidPaginationRefused() throws Exception {
        for (String bad : List.of("page=0", "size=51", "page=abc", "size=-1")) {
            assertError(get("/shelf/books?" + bad, null), 400, "INVALID_PAGINATION");
        }
    }

    void assertInvalidIdsRefused() throws Exception {
        for (String bad : List.of("abc", "1.5", "one", "1e3", "%20")) {
            assertError(get("/shelf/books/" + bad, null), 400, "INVALID_ID");
        }
    }

    void assertMissingBooksNotFound() throws Exception {
        for (String missing : MISSING_IDS) {
            assertError(get("/shelf/books/" + missing, null), 404, "BOOK_NOT_FOUND");
        }
    }

    private List<Check> tokenChecks() {
        return concat(List.of(ShelfContract::assertTheSpecListsAnAdminAndReaders),
                USERS.stream().<Check>map(user -> () -> assertTokenIssuedTo(user)).toList());
    }

    private static void assertTheSpecListsAnAdminAndReaders() {
        assertThat(USERS).as("users read from the spec").hasSize(3);
        assertThat(USERS).extracting(SpecUser::role).as("roles of the spec's users").contains("ADMIN", "READER");
    }

    private void assertTokenIssuedTo(SpecUser user) throws Exception {
        HttpResponse<String> response = post("/shelf/auth/token", credentials(user));

        assertThat(response.statusCode()).as("token for %s", user.username()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).as("Content-Type of the token for %s",
                user.username()).get().asString().startsWith("application/json");
        JsonNode body = JSON.readTree(response.body());
        assertThat(names(body)).as("field names of the token for %s", user.username())
                .isEqualTo(Set.of("token", "role", "expiresIn"));
        assertThat(body.get("token").stringValue()).as("token for %s", user.username()).isNotBlank();
        assertThat(body.get("role").stringValue()).as("role of %s", user.username()).isEqualTo(user.role());
        assertThat(body.get("expiresIn").isIntegralNumber()).as("expiresIn is a whole number").isTrue();
        assertThat(body.get("expiresIn").longValue()).as("expiresIn of the token for %s", user.username())
                .isEqualTo(3600);
    }

    private String adminToken() throws Exception {
        return tokenOf("ADMIN");
    }

    private String readerToken() throws Exception {
        return tokenOf("READER");
    }

    private String tokenOf(String role) throws Exception {
        return tokenOf(nthUserWith(role, 0));
    }

    // A reader who is not the first: the orders of the first reader are not this reader's.
    private String otherReaderToken() throws Exception {
        return tokenOf(nthUserWith("READER", 1));
    }

    private static SpecUser nthUserWith(String role, int skipped) {
        return USERS.stream().filter(row -> row.role().equals(role)).skip(skipped).findFirst()
                .orElseThrow(() -> new IllegalStateException("The Shelf spec lists fewer than " + (skipped + 1)
                        + " users with the role " + role + "; add one to the users table of " + SPEC + "."));
    }

    private String tokenOf(SpecUser user) throws Exception {
        return JSON.readTree(post("/shelf/auth/token", credentials(user)).body()).get("token").stringValue();
    }

    private static String credentials(SpecUser user) {
        return "{\"username\":\"" + user.username() + "\",\"password\":\"" + user.password() + "\"}";
    }

    /**
     * Every write answers 401 UNAUTHENTICATED with no Authorization header and 403 FORBIDDEN with a
     * reader's token, and changes nothing.
     */
    void assertWritesNeedAnAdmin() throws Exception {
        Optional<String> reader = bearer(readerToken());
        assertError(write("POST", "/shelf/books", NEW_BOOK, Optional.empty()), 401, "UNAUTHENTICATED");
        assertError(write("POST", "/shelf/books", NEW_BOOK, reader), 403, "FORBIDDEN");
        assertError(write("PUT", "/shelf/books/2", NEW_BOOK, Optional.empty()), 401, "UNAUTHENTICATED");
        assertError(write("PUT", "/shelf/books/2", NEW_BOOK, reader), 403, "FORBIDDEN");
        assertError(write("PATCH", "/shelf/books/2", PATCH, Optional.empty()), 401, "UNAUTHENTICATED");
        assertError(write("PATCH", "/shelf/books/2", PATCH, reader), 403, "FORBIDDEN");
        assertError(write("DELETE", "/shelf/books/2", "", Optional.empty()), 401, "UNAUTHENTICATED");
        assertError(write("DELETE", "/shelf/books/2", "", reader), 403, "FORBIDDEN");
        assertBookServed(seed(2));
    }

    /**
     * After {@link #assertIdsStartAgainAfterAReset}, book 26 is the new book: PATCH changes only the
     * fields it sends, 0 and [] included.
     */
    void assertUpdates() throws Exception {
        HttpResponse<String> patched = write("PATCH", "/shelf/books/26", PATCH, bearer(adminToken()));
        assertThat(patched.statusCode()).as("status of PATCH /shelf/books/26").isEqualTo(200);
        assertWrittenBook(patched.body(), PATCHED_AS_STORED, "12.50");
        assertWrittenBook(get("/shelf/books/26", null).body(), PATCHED_AS_STORED, "12.50");
    }

    /** DELETE of book 26 answers 204 with no body. */
    void assertDeletes() throws Exception {
        HttpResponse<String> deleted = write("DELETE", "/shelf/books/26", "", bearer(adminToken()));
        assertThat(deleted.statusCode()).as("status of DELETE /shelf/books/26").isEqualTo(204);
        assertThat(deleted.body()).as("body of DELETE /shelf/books/26").isEmpty();
    }

    /** After {@link #assertDeletes}, a second DELETE of book 26 answers 404 BOOK_NOT_FOUND. */
    void assertASecondDeleteIsNotFound() throws Exception {
        assertError(write("DELETE", "/shelf/books/26", "", bearer(adminToken())), 404, "BOOK_NOT_FOUND");
    }

    /** The book deleted by {@link #assertDeletes} is not found by id. */
    void assertADeletedBookIsNotFound() throws Exception {
        assertError(get("/shelf/books/26", null), 404, "BOOK_NOT_FOUND");
    }

    /** A deleted seed book comes back with a reset. */
    void assertResetRestoresADeletedBook() throws Exception {
        assertThat(write("DELETE", "/shelf/books/25", "", bearer(adminToken())).statusCode())
                .as("status of DELETE /shelf/books/25").isEqualTo(204);
        assertThat(post("/shelf/reset", null).statusCode()).as("reset").isEqualTo(204);
        assertBookServed(seed(25));
    }

    /**
     * POST answers 201 with book 26 as stored and an absolute Location on this port that GET reads as
     * given; 26 also shows that the refused writes before stored nothing.
     */
    void assertCreates() throws Exception {
        HttpResponse<String> created = write("POST", "/shelf/books", NEW_BOOK, bearer(adminToken()));
        assertThat(created.statusCode()).as("status of POST /shelf/books").isEqualTo(201);
        String location = created.headers().firstValue("Location").orElse("");
        assertThat(location).as("Location of the created book").isEqualTo(uri("/shelf/books/26").toString());
        assertWrittenBook(created.body(), NEW_BOOK_AS_STORED, "12.50");
        assertWrittenBook(at(URI.create(location)).body(), NEW_BOOK_AS_STORED, "12.50");
    }

    /** After {@link #assertCreates}, PUT of book 26 answers 200 and stores the replacement whole. */
    void assertReplaces() throws Exception {
        HttpResponse<String> replaced = write("PUT", "/shelf/books/26", REPLACEMENT, bearer(adminToken()));
        assertThat(replaced.statusCode()).as("status of PUT /shelf/books/26").isEqualTo(200);
        assertWrittenBook(replaced.body(), REPLACEMENT_AS_STORED, "14.00");
        assertWrittenBook(get("/shelf/books/26", null).body(), REPLACEMENT_AS_STORED, "14.00");
    }

    /** The first book created after a reset is 26 again. */
    void assertIdsStartAgainAfterAReset() throws Exception {
        assertThat(post("/shelf/reset", null).statusCode()).as("reset").isEqualTo(204);
        assertThat(write("POST", "/shelf/books", NEW_BOOK, bearer(adminToken())).headers().firstValue("Location"))
                .as("Location of the first book after a reset").contains(uri("/shelf/books/26").toString());
    }

    /**
     * The body is book 26, the first book created after a reset, as expected field for field, with its
     * price written as {@code price}.
     */
    static void assertWrittenBook(String body, String expectedWithoutId, String price) {
        ObjectNode expected = (ObjectNode) JSON.readTree(expectedWithoutId);
        ObjectNode book = (ObjectNode) JSON.readTree(body);
        assertThat(book.get("id").longValue()).as("id").isEqualTo(26);
        book.remove("id");
        assertThat(book).as("the written book").isEqualTo(expected);
        assertThat(body).as("price with exactly two decimals (FUNCTIONAL-REQUIREMENT-22)")
                .contains("\"price\":" + price + ",");
    }

    void assertBadCredentialsRefused() throws Exception {
        for (String body : List.of("{\"username\":\"admin\",\"password\":\"reader-pass\"}",
                "{\"username\":\"nobody\",\"password\":\"x\"}", "{\"username\":\"admin\"}", "{}", "not json", "")) {
            assertError(post("/shelf/auth/token", body), 401, "INVALID_CREDENTIALS");
        }
    }

    /** The admin token, fetched exactly as academy-junit's systemUnderTest spec fetches it, works. */
    void assertTokenWorks(String adminToken) throws Exception {
        assertThat(get("/shelf/books/2", adminToken).statusCode()).as("the systemUnderTest spec's admin token works").isEqualTo(200);
    }

    private List<Check> resetChecks(Set<Long> changedBooks) {
        return List.of(
                this::assertAResetAnswers204WithAnEmptyBody,
                () -> assertAResetRestoresTheSeedExcept(changedBooks),
                this::assertAResetKeepsTheTokens);
    }

    private void assertAResetAnswers204WithAnEmptyBody() throws Exception {
        HttpResponse<String> reset = post("/shelf/reset", null);

        assertThat(reset.statusCode()).as("status of POST /shelf/reset").isEqualTo(204);
        assertThat(reset.body()).as("body of POST /shelf/reset").isEmpty();
    }

    private void assertAResetRestoresTheSeedExcept(Set<Long> changedBooks) throws Exception {
        post("/shelf/reset", null);

        assertSeedServedExcept(changedBooks);
    }

    private void assertAResetKeepsTheTokens() throws Exception {
        String adminToken = adminToken();

        post("/shelf/reset", null);

        assertThat(get("/shelf/books/2", adminToken).statusCode()).as("a reset does not revoke tokens").isEqualTo(200);
    }

    private List<Check> invalidOrderChecks() {
        return List.of(
                this::assertAResetAnswersNoContent,
                () -> assertError(write("POST", "/shelf/orders", SPEC_ORDER, Optional.empty()), 401, "UNAUTHENTICATED"),
                () -> assertRefusedAsInvalid("[]"),
                () -> assertRefusedAsInvalid("{}", "lines"),
                () -> assertRefusedAsInvalid("{\"lines\":[]}", "lines"),
                () -> assertRefusedAsInvalid(lines("{\"bookId\":999,\"quantity\":1}"), "lines[0].bookId"),
                () -> assertRefusedAsInvalid(lines("{\"bookId\":7,\"quantity\":0}"), "lines[0].quantity"),
                () -> assertRefusedAsInvalid(lines("7"), "lines[0].bookId", "lines[0].quantity"));
    }

    private List<Check> outOfStockChecks() {
        return List.of(
                this::assertAResetAnswersNoContent,
                () -> assertRefusedAsOutOfStock(lines(orderLine(5, seed(5).stock() + 1))),
                () -> assertRefusedAsOutOfStock(lines(orderLine(5, seed(5).stock()), orderLine(5, 1))),
                () -> assertRefusedAsOutOfStock(lines("{\"bookId\":4,\"quantity\":1e400}")),
                () -> assertBookServed(seed(5)),
                () -> assertBookServed(seed(4)));
    }

    private List<Check> orderPlacingChecks() {
        return orderPlacingChecks(SPEC_ORDER_AS_PLACED, seed(7).stock() - 5);
    }

    // The refused orders come first, so a refusal that still takes an order id shows as an order other than 1.
    // The last reset leaves the seed for the next check.
    private List<Check> orderPlacingChecks(String specOrderAnswer, int stockOfBookSevenAfter) {
        return List.of(
                this::assertAResetAnswersNoContent,
                () -> assertRefusedAsInvalid("{}", "lines"),
                () -> assertRefusedAsOutOfStock(lines(orderLine(5, seed(5).stock() + 1))),
                () -> assertPlacedAsOrderOne(SPEC_ORDER, specOrderAnswer, "after the refused orders"),
                () -> assertStockOf(7, stockOfBookSevenAfter, "the order"),
                this::assertAResetAnswersNoContent,
                () -> assertBookServed(seed(7)),
                () -> assertPlacedAsOrderOne(SPEC_ORDER, specOrderAnswer, "again after a reset"),
                this::assertAResetAnswersNoContent);
    }

    private void assertRefusedAsInvalid(String order, String... fields) throws Exception {
        assertValidationFailed(write("POST", "/shelf/orders", order, bearer(readerToken())), fields);
    }

    private void assertRefusedAsOutOfStock(String order) throws Exception {
        assertError(write("POST", "/shelf/orders", order, bearer(readerToken())), 409, "OUT_OF_STOCK");
    }

    private void assertPlacedAsOrderOne(String order, String answer, String when) throws Exception {
        HttpResponse<String> placed = write("POST", "/shelf/orders", order, bearer(readerToken()));

        assertThat(placed.statusCode()).as("status of POST /shelf/orders %s", when).isEqualTo(201);
        assertThat(placed.headers().firstValue("Content-Type")).as("Content-Type of POST /shelf/orders %s", when).get()
                .asString().startsWith("application/json");
        assertThat(placed.headers().firstValue("Location")).as("Location of the order placed %s", when)
                .contains(uri("/shelf/orders/1").toString());
        assertThat(placed.body()).as("the order placed %s, every amount with two decimals", when).isEqualTo(answer);
    }

    private void assertStockOf(long bookId, int expected, String after) throws Exception {
        assertThat(stockOf(bookId)).as("stock of book %d after %s", bookId, after).isEqualTo(expected);
    }

    private void assertAResetAnswersNoContent() throws Exception {
        assertThat(post("/shelf/reset", null).statusCode()).as("status of POST /shelf/reset").isEqualTo(204);
    }

    private List<Check> orderReadingChecks() {
        return orderReadingChecks(SPEC_ORDER_AS_PLACED);
    }

    private List<Check> orderReadingChecks(String specOrderAnswer) {
        return concat(ordersOfEachUserChecks(specOrderAnswer), oneOrderChecks(specOrderAnswer));
    }

    private List<Check> ordersOfEachUserChecks(String specOrderAnswer) {
        return List.of(
                this::placeTheSpecOrderAfterAReset,
                () -> assertJson(get("/shelf/orders", readerToken()), "GET /shelf/orders as the reader",
                        "[" + specOrderAnswer + "]"),
                () -> assertJson(get("/shelf/orders", adminToken()), "GET /shelf/orders as an admin", "[]"),
                () -> assertJson(get("/shelf/orders", otherReaderToken()), "GET /shelf/orders as another reader", "[]"),
                () -> assertError(get("/shelf/orders", null), 401, "UNAUTHENTICATED"));
    }

    // The checks that end with a reset come last, so the next check starts from the seed.
    private List<Check> oneOrderChecks(String specOrderAnswer) {
        return concat(List.of(
                this::placeTheSpecOrderAfterAReset,
                () -> assertError(get("/shelf/orders/1", otherReaderToken()), 404, "ORDER_NOT_FOUND"),
                this::assertAnotherReadersOrderLooksLikeAMissingOne),
                orderOneReadByIdChecks(specOrderAnswer));
    }

    private List<Check> orderOneReadByIdChecks(String specOrderAnswer) {
        return List.of(
                this::placeTheSpecOrderAfterAReset,
                () -> assertJson(get("/shelf/orders/1", readerToken()), "GET /shelf/orders/1 as the reader",
                        specOrderAnswer),
                () -> assertTheReaderReadsTheSpecOrderAtItsLocation(specOrderAnswer),
                () -> assertJson(get("/shelf/orders/1", adminToken()), "GET /shelf/orders/1 as an admin", specOrderAnswer),
                () -> assertError(get("/shelf/orders/1", null), 401, "UNAUTHENTICATED"),
                () -> assertError(get("/shelf/orders/abc", readerToken()), 400, "INVALID_ID"),
                this::assertAResetAnswersNoContent,
                () -> assertError(get("/shelf/orders/1", readerToken()), 404, "ORDER_NOT_FOUND"));
    }

    private void assertTheReaderReadsTheSpecOrderAtItsLocation(String specOrderAnswer) throws Exception {
        URI location = placeTheSpecOrderAfterAReset();

        HttpResponse<String> read = send(HttpRequest.newBuilder(location).timeout(Duration.ofSeconds(5)).GET()
                .header("Authorization", "Bearer " + readerToken()));

        assertJson(read, "GET of the order's Location as the reader", specOrderAnswer);
    }

    // The order of the check before is the reader's, so another reader must get the answer for a missing order.
    private void assertAnotherReadersOrderLooksLikeAMissingOne() throws Exception {
        String otherReader = otherReaderToken();
        String missing = get("/shelf/orders/999", otherReader).body();

        HttpResponse<String> someoneElses = get("/shelf/orders/1", otherReader);

        assertThat(someoneElses.body()).as("another reader's order looks like a missing one")
                .isEqualTo(missing.replace("999", "1"));
    }

    private URI placeTheSpecOrderAfterAReset() throws Exception {
        assertAResetAnswersNoContent();

        HttpResponse<String> placed = write("POST", "/shelf/orders", SPEC_ORDER, bearer(readerToken()));

        assertThat(placed.statusCode()).as("status of the reader's order").isEqualTo(201);
        return URI.create(placed.headers().firstValue("Location")
                .orElseThrow(() -> new AssertionError("The reader's order was answered without a Location header.")));
    }

    private static void assertJson(HttpResponse<String> response, String request, String body) {
        assertThat(response.statusCode()).as("status of %s", request).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).as("Content-Type of %s", request).get().asString()
                .startsWith("application/json");
        assertThat(response.body()).as("body of %s", request).isEqualTo(body);
    }

    private static String lines(String... lines) {
        return "{\"lines\":[" + String.join(",", lines) + "]}";
    }

    private int stockOf(long bookId) throws Exception {
        return JSON.readTree(get("/shelf/books/" + bookId, null).body()).get("stock").intValue();
    }

    private static void assertValidationFailed(HttpResponse<String> response, String... fields) {
        assertThat(response.statusCode()).as("status for VALIDATION_FAILED").isEqualTo(400);
        assertThat(response.headers().firstValue("Content-Type")).as("Content-Type of the VALIDATION_FAILED answer")
                .get().asString().startsWith("application/json");
        JsonNode body = JSON.readTree(response.body());
        assertThat(names(body)).as("error shape with fields").isEqualTo(Set.of("error", "message", "fields"));
        assertThat(body.get("error").stringValue()).as("error code of %s", response.body())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(body.get("message").stringValue()).as("message of the VALIDATION_FAILED answer is not blank")
                .isNotBlank();
        List<String> named = new ArrayList<>();
        body.get("fields").forEach(field -> named.add(field.get("field").stringValue()));
        assertThat(named).as("the fields named in %s", response.body()).containsExactly(fields);
    }

    static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as("status for %s", code).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type")).as("Content-Type of the %s answer", code).get()
                .asString().startsWith("application/json");
        JsonNode body = JSON.readTree(response.body());
        assertThat(names(body)).as("error shape without fields").isEqualTo(Set.of("error", "message"));
        assertThat(body.get("error").stringValue()).as("error code of %s", response.body()).isEqualTo(code);
        assertThat(body.get("message").stringValue()).as("message of the %s answer is not blank", code).isNotBlank();
    }

    static Set<String> names(JsonNode node) {
        return Set.copyOf(node.propertyNames());
    }

    HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(5)).GET();
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return send(request);
    }

    /** The request academy-junit's TokenCache sends: JSON body, no Origin, no X-Academy-Client. */
    HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .POST(body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return send(request);
    }

    /** A write with a JSON body and the Authorization value given, or none. */
    HttpResponse<String> write(String method, String path, String body, Optional<String> authorization)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        authorization.ifPresent(header -> request.header("Authorization", header));
        return send(request);
    }

    /** A GET of an absolute URL, as a client follows a Location. */
    HttpResponse<String> at(URI location) throws Exception {
        return send(HttpRequest.newBuilder(location).timeout(Duration.ofSeconds(5)).GET());
    }

    static Optional<String> bearer(String token) {
        return Optional.of("Bearer " + token);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        selector.ifPresent(id -> request.header(HEADER, id));
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}

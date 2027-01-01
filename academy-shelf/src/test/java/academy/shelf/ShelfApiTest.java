package academy.shelf;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every decision the Shelf's handler owns, checked byte for byte as a client receives it. The
 * expected answers are the ones the Shelf gave on its earlier web framework.
 */
class ShelfApiTest {

    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-20T14:52:42.483Z"), ZoneOffset.UTC);
    static final String BOOK_1 = "{\"id\":1,\"title\":\"Testing in the Dark\",\"author\":\"Mira Ivanova\","
            + "\"isbn\":\"9780000000001\",\"price\":24.50,\"stock\":12,\"tags\":[\"testing\",\"craft\"]}";
    static final String BOOK_3 = "{\"id\":3,\"title\":\"Boundaries and Other Lies\",\"author\":\"Petar Kolev\","
            + "\"isbn\":\"9780000000003\",\"price\":18.90,\"stock\":7,\"tags\":[\"test-design\"]}";
    static final String JSON = "application/json";
    static final Map.Entry<String, String> IDENTITY = Map.entry("X-Academy-Identity", "kalinka");

    final Tokens tokens = new Tokens(CLOCK);
    final ShelfApi shelf = new ShelfApi(new Shelf(), tokens, CLOCK);

    ShelfResponse get(String target, String... headers) {
        return send("GET", target, "", headers);
    }

    ShelfResponse send(String method, String target, String body, String... headers) {
        int question = target.indexOf('?');
        String path = question < 0 ? target : target.substring(0, question);
        String query = question < 0 ? "" : target.substring(question + 1);
        Map<String, List<String>> named = new LinkedHashMap<>();
        for (String header : headers) {
            int colon = header.indexOf(':');
            named.computeIfAbsent(header.substring(0, colon), name -> new ArrayList<>())
                    .add(header.substring(colon + 1).strip());
        }
        return shelf.answer(new ShelfRequest(method, path, query, named, body.getBytes(StandardCharsets.UTF_8)));
    }

    static void assertAnswer(ShelfResponse response, int status, String contentType, String body) {
        assertThat(response.status()).as("status").isEqualTo(status);
        assertThat(response.header("Content-Type")).as("Content-Type").contains(contentType);
        assertThat(response.bodyText()).as("body").isEqualTo(body);
    }

    static void assertStatusAlone(ShelfResponse response, int status) {
        assertThat(response.status()).as("status").isEqualTo(status);
        assertThat(response.headers()).as("headers").containsExactly(IDENTITY);
        assertThat(response.body()).as("body").isEmpty();
    }

    static String routingError(int status, String reason, String path) {
        return "{\"timestamp\":\"2026-11-20T14:52:42.483Z\",\"status\":" + status + ",\"error\":\"" + reason
                + "\",\"path\":\"" + path + "\"}";
    }

    /** The ids and the four counters of a page of books. */
    record Page(List<Long> ids, int page, int size, int total, int totalPages) {
    }

    Page page(String query, String... headers) {
        ShelfResponse response = get("/shelf/books" + query, headers);
        assertThat(response.status()).as("status of GET /shelf/books%s", query).isEqualTo(200);
        JsonNode body = JsonMapper.builder().build().readTree(response.bodyText());
        List<Long> ids = new ArrayList<>();
        body.get("items").forEach(book -> ids.add(book.get("id").longValue()));
        return new Page(ids, body.get("page").intValue(), body.get("size").intValue(), body.get("total").intValue(),
                body.get("totalPages").intValue());
    }

    static List<Long> ids(long first, long last) {
        return LongStream.rangeClosed(first, last).boxed().toList();
    }

    int stockOf(long bookId) {
        JsonNode book = JsonMapper.builder().build().readTree(get("/shelf/books/" + bookId).bodyText());
        return book.get("stock").intValue();
    }

    static final String HOST = "Host: localhost:8080";
    static final String VALID = "{\"title\":\"Oracles in Practice\",\"author\":\"Iva Petkova\","
            + "\"isbn\":\"9781111111112\",\"price\":12.99,\"stock\":3,\"tags\":[\"oracles\"]}";
    static final String NOT_AN_OBJECT = "{\"error\":\"VALIDATION_FAILED\","
            + "\"message\":\"The body must be a JSON object.\",\"fields\":[]}";

    /** The valid book of {@link #VALID} as the Shelf answers it under this id. */
    static String stored(long id) {
        return "{\"id\":" + id + ",\"title\":\"Oracles in Practice\",\"author\":\"Iva Petkova\","
                + "\"isbn\":\"9781111111112\",\"price\":12.99,\"stock\":3,\"tags\":[\"oracles\"]}";
    }

    String adminToken() {
        return "Authorization: Bearer " + tokens.issue(TokensTest.ADMIN);
    }

    static User user(String username) {
        return Tokens.signIn(username, username + "-pass").orElseThrow();
    }

    /** A request to localhost:8080 with a token of this user. */
    ShelfResponse signedInAs(User user, String method, String target, String body, String... headers) {
        String[] all = Stream.concat(Stream.of(HOST, "Authorization: Bearer " + tokens.issue(user)),
                Arrays.stream(headers)).toArray(String[]::new);
        return send(method, target, body, all);
    }

    /** A request to localhost:8080 with an admin token, as academy-junit's systemUnderTest spec sends it. */
    ShelfResponse asAdmin(String method, String target, String body, String... headers) {
        String[] all = Stream.concat(Stream.of(HOST, adminToken()), Arrays.stream(headers)).toArray(String[]::new);
        return send(method, target, body, all);
    }

    @Nested
    class Books {

        @Test
        void aBookIsAnsweredAsJson() {
            assertAnswer(get("/shelf/books/1"), 200, JSON, BOOK_1);
        }

        @Test
        void aWholeNumberWithNoBookIsBookNotFound() {
            assertAnswer(get("/shelf/books/999"), 404, JSON,
                    "{\"error\":\"BOOK_NOT_FOUND\",\"message\":\"No book with id 999\"}");
        }

        @Test
        void aNumberTooLargeForALongIsStillBookNotFound() {
            assertAnswer(get("/shelf/books/99999999999999999999999"), 404, JSON,
                    "{\"error\":\"BOOK_NOT_FOUND\",\"message\":\"No book with id 99999999999999999999999\"}");
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "1.5", "1.json", "+1"})
        void anIdThatIsNotAWholeNumberIsInvalid(String id) {
            assertAnswer(get("/shelf/books/" + id), 400, JSON,
                    "{\"error\":\"INVALID_ID\",\"message\":\"The book id must be a whole number, was \\\""
                            + id + "\\\"\"}");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/shelf/books/%31", "/shelf/books/1;x=y", "/shelf/b%6Foks/1"})
        void theIdIsReadDecodedWithoutPathParameters(String path) {
            assertAnswer(get(path), 200, JSON, BOOK_1);
        }
    }

    @Nested
    class BookList {

        static final String BOOK_25 = "{\"id\":25,\"title\":\"Last Page Wins\",\"author\":\"Desislava Bozhilova\","
                + "\"isbn\":\"9780000000025\",\"price\":7.50,\"stock\":22,\"tags\":[\"http\"]}";
        static final List<Long> MIRA_IVANOVA = List.of(1L, 6L, 11L, 16L);

        static String invalid(String message) {
            return "{\"error\":\"INVALID_PAGINATION\",\"message\":\"" + message + "\"}";
        }

        @Test
        void theFirstPageHoldsTheFirstTenBooksByDefault() {
            assertThat(page("")).isEqualTo(new Page(ids(1, 10), 1, 10, 25, 3));
        }

        @Test
        void aPageIsTheSliceOfItsSizeInIdOrder() {
            assertThat(page("?page=4&size=7")).isEqualTo(new Page(ids(22, 25), 4, 7, 25, 4));
        }

        @Test
        void thePageBodyKeepsTheFieldOrderOfTheSpec() {
            assertAnswer(get("/shelf/books?page=5&size=6"), 200, JSON,
                    "{\"items\":[" + BOOK_25 + "],\"page\":5,\"size\":6,\"total\":25,\"totalPages\":5}");
        }

        @ParameterizedTest
        @CsvSource({"5, 7, 4", "26, 1, 25", "2147483647, 50, 1"})
        void aPagePastTheLastIsEmpty(int page, int size, int totalPages) {
            assertThat(page("?page=" + page + "&size=" + size))
                    .isEqualTo(new Page(List.of(), page, size, 25, totalPages));
        }

        @Test
        void theSmallestAndTheLargestSizeAreAccepted() {
            assertThat(page("?size=1")).as("size 1").isEqualTo(new Page(List.of(1L), 1, 1, 25, 25));
            assertThat(page("?size=50")).as("size 50").isEqualTo(new Page(ids(1, 25), 1, 50, 25, 1));
        }

        @Test
        void leadingZerosStillMakeAWholeNumber() {
            assertThat(page("?page=02&size=007")).isEqualTo(new Page(ids(8, 14), 2, 7, 25, 4));
        }

        @ParameterizedTest
        @ValueSource(strings = {"Mira%20Ivanova", "mira+ivanova", "MIRA%20IVANOVA"})
        void theAuthorFilterMatchesTheWholeNameInAnyCase(String author) {
            assertThat(page("?author=" + author)).isEqualTo(new Page(MIRA_IVANOVA, 1, 10, 4, 1));
        }

        @Test
        void aFilteredListIsPagedToo() {
            assertThat(page("?author=Mira%20Ivanova&page=2&size=3")).isEqualTo(new Page(List.of(16L), 2, 3, 4, 2));
        }

        @ParameterizedTest
        @ValueSource(strings = {"Nobody", "", "Mira", "%20Mira%20Ivanova", "Mira%20Ivanova%20",
                "Mira%20Ivanova&author=Mira%20Ivanova"})
        void anAuthorThatMatchesNoBookGivesAnEmptyFirstPage(String author) {
            assertAnswer(get("/shelf/books?author=" + author), 200, JSON,
                    "{\"items\":[],\"page\":1,\"size\":10,\"total\":0,\"totalPages\":0}");
        }

        @ParameterizedTest
        @ValueSource(strings = {"?page=%zz", "?=x&page=2", "?size=5&x=%C3", "?sort=title"})
        void aQueryThatDoesNotDecodeOrNamesNothingKnownGivesTheFirstPage(String query) {
            assertThat(page(query)).isEqualTo(new Page(ids(1, 10), 1, 10, 25, 3));
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {"page=0|0", "page=-1|-1", "page=abc|abc", "page=1.5|1.5", "page=+2|' 2'",
                "page=|''", "page=2147483648|2147483648", "page=2&page=3|2,3"})
        void aPageThatIsNotAWholeNumberOfOneOrMoreIsInvalid(String query, String shown) {
            assertAnswer(get("/shelf/books?" + query), 400, JSON,
                    invalid("The page must be a whole number of 1 or more, was \\\"" + shown + "\\\""));
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {"size=0|0", "size=51|51", "size=-5|-5", "size=x|x", "size=|''",
                "size=2147483648|2147483648"})
        void aSizeOutsideOneToFiftyIsInvalid(String query, String shown) {
            assertAnswer(get("/shelf/books?" + query), 400, JSON,
                    invalid("The size must be a whole number from 1 to 50, was \\\"" + shown + "\\\""));
        }

        @Test
        void anInvalidPageIsReportedBeforeAnInvalidSize() {
            assertAnswer(get("/shelf/books?size=51&page=0"), 400, JSON,
                    invalid("The page must be a whole number of 1 or more, was \\\"0\\\""));
        }

        @Test
        void aLongInvalidValueIsEchoedCutToEightyCharacters() {
            assertAnswer(get("/shelf/books?size=" + "9".repeat(81)), 400, JSON,
                    invalid("The size must be a whole number from 1 to 50, was \\\"" + "9".repeat(80) + "...\\\""));
        }

        @Test
        void headAnswersTheListWithoutTheBody() {
            ShelfResponse response = send("HEAD", "/shelf/books", "");

            assertThat(response.status()).isEqualTo(200);
            assertThat(response.header("Content-Type")).contains(JSON);
            assertThat(response.body()).isEmpty();
        }

        @Test
        void optionsListsTheMethodsOfTheList() {
            assertThat(send("OPTIONS", "/shelf/books", "").headers()).containsExactly(
                    Map.entry("Allow", "GET,HEAD,POST,OPTIONS"), Map.entry("Accept-Patch", ""), IDENTITY);
        }

        @Test
        void aPutToTheListIsNotAllowed() {
            ShelfResponse response = send("PUT", "/shelf/books", "");

            assertAnswer(response, 405, JSON, routingError(405, "Method Not Allowed", "/shelf/books"));
            assertThat(response.header("Allow")).contains("GET,HEAD,POST,OPTIONS");
        }

        @Test
        void aClientThatAcceptsNoJsonIsNotAcceptable() {
            assertThat(get("/shelf/books", "Accept: application/xml").status()).isEqualTo(406);
        }

        @Test
        void theListTakesTheJsonTypeTheClientNamed() {
            assertThat(get("/shelf/books", "Accept: application/json;charset=UTF-8").header("Content-Type"))
                    .contains("application/json;charset=UTF-8");
        }

        @Test
        void anUnknownBugIsRefusedOnTheList() {
            assertAnswer(get("/shelf/books", "X-Academy-Bug: nope"), 400, "application/json;charset=UTF-8",
                    UnknownBugs.refusal("nope"));
        }
    }

    @Nested
    class PlantedBugs {

        /** Book 7 fits its stock, book 5 does not: a refusal that still lowered book 7 would show. */
        static final String REFUSED_WITH_A_LINE_THAT_FITS = Ordering.lines(Ordering.line("7", "5"),
                Ordering.line("5", "2"));

        @Test
        void book500AnswersTheFirstBookWithAServerError() {
            assertAnswer(get("/shelf/books/1", "X-Academy-Bug: lesson-01-book-get-500"), 500, JSON,
                    "{\"error\":\"INTERNAL_ERROR\",\"message\":\"Unexpected server error\"}");
        }

        @Test
        void bookTextPlainAnswersTheFirstBookAsPlainText() {
            assertAnswer(get("/shelf/books/1", "X-Academy-Bug: lesson-01-book-get-text-plain"), 200, "text/plain",
                    BOOK_1);
        }

        @Test
        void theBookBugsLeaveEveryOtherBookAlone() {
            assertThat(get("/shelf/books/2", "X-Academy-Bug: lesson-01-book-get-500").status())
                    .as("status of book 2 under lesson-01-book-get-500").isEqualTo(200);
            assertThat(get("/shelf/books/2", "X-Academy-Bug: lesson-01-book-get-text-plain").header("Content-Type"))
                    .as("Content-Type of book 2 under lesson-01-book-get-text-plain").contains(JSON);
        }

        @Test
        void missing200AnswersAnUnknownIdWithAnEmptyObject() {
            assertAnswer(get("/shelf/books/999", "X-Academy-Bug: lesson-01-missing-200-empty"), 200, JSON, "{}");
        }

        @Test
        void missing500AnswersAnUnknownIdWithAServerError() {
            assertAnswer(get("/shelf/books/999", "X-Academy-Bug: lesson-01-missing-500"), 500, JSON,
                    "{\"error\":\"INTERNAL_ERROR\",\"message\":\"Unexpected server error\"}");
        }

        @Test
        void missing204AnswersAnUnknownIdWithNoContent() {
            assertStatusAlone(get("/shelf/books/999", "X-Academy-Bug: lesson-01-missing-204"), 204);
        }

        @Test
        void h1AnswersAnUnknownIdAsAnInvalidId() {
            assertAnswer(get("/shelf/books/999", "X-Academy-Bug: lesson-01-hidden-bug-1"), 400, JSON,
                    "{\"error\":\"INVALID_ID\",\"message\":\"Book id must be a number\"}");
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-01-missing-200-empty", "lesson-01-missing-500", "lesson-01-missing-204",
                "lesson-01-hidden-bug-1"})
        void theMissingBugsLeaveAnExistingBookAlone(String bug) {
            assertAnswer(get("/shelf/books/1", "X-Academy-Bug: " + bug), 200, JSON, BOOK_1);
        }

        @Test
        void spacesAroundAKnownIdAreIgnored() {
            assertThat(get("/shelf/books/999", "X-Academy-Bug:   lesson-01-missing-500  ").status()).isEqualTo(500);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-01-book-get-500", "lesson-01-book-get-text-plain",
                "lesson-01-missing-200-empty", "lesson-01-missing-500", "lesson-01-missing-204",
                "lesson-01-hidden-bug-1"})
        void theLessonOneBugsLeaveTheListOfBooksAlone(String bug) {
            String correct = get("/shelf/books").bodyText();

            assertAnswer(get("/shelf/books", "X-Academy-Bug: " + bug), 200, JSON, correct);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-01-book-get-500", "lesson-01-book-get-text-plain",
                "lesson-01-missing-200-empty", "lesson-01-missing-500", "lesson-01-missing-204",
                "lesson-01-hidden-bug-1"})
        void theLessonOneBugsLeaveBookThreeAlone(String bug) {
            assertAnswer(get("/shelf/books/3", "X-Academy-Bug: " + bug), 200, JSON, BOOK_3);
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {
                "lesson-02-bad-and-good-example-wrong-title|\"title\":\"Boundaries and Other Lies\""
                        + "|\"title\":\"Assertions You Can Trust\"",
                "lesson-02-bad-and-good-example-author-empty|\"author\":\"Petar Kolev\"|\"author\":\"\"",
                "lesson-02-isbn-dropped|\"isbn\":\"9780000000003\",|''",
                "lesson-02-stock-as-string|\"stock\":7|\"stock\":\"7\"",
                "lesson-02-author-from-other-book|\"author\":\"Petar Kolev\"|\"author\":\"Ana Dimitrova\"",
                "lesson-02-hidden-bug-1|\"title\":\"Boundaries and Other Lies\""
                        + "|\"title\":\"Boundaries and Other Lies \""})
        void aLessonTwoBugChangesOneFieldOfBookThree(String bug, String correctField, String changedField) {
            assertAnswer(get("/shelf/books/3", "X-Academy-Bug: " + bug), 200, JSON,
                    BOOK_3.replace(correctField, changedField));
        }

        @Test
        void filterIgnoredAnswersTheUnfilteredPageAsked() {
            String bug = "X-Academy-Bug: lesson-03-bad-and-good-example-filter-ignored";

            assertThat(page("?author=Mira%20Ivanova", bug)).as("the first page")
                    .isEqualTo(new Page(ids(1, 10), 1, 10, 25, 3));
            assertThat(page("?author=Mira%20Ivanova&page=2&size=3", bug)).as("page 2 at size 3")
                    .isEqualTo(new Page(ids(4, 6), 2, 3, 25, 9));
        }

        @Test
        void filterDropsLastMatchLosesTheLastMatchOfAFilteredList() {
            String bug = "X-Academy-Bug: lesson-03-bad-and-good-example-filter-drops-last-match";

            assertThat(page("?author=Mira%20Ivanova", bug)).as("a filtered list")
                    .isEqualTo(new Page(List.of(1L, 6L, 11L), 1, 10, 3, 1));
            assertThat(page("?author=Nobody", bug)).as("a filter with no match")
                    .isEqualTo(new Page(List.of(), 1, 10, 0, 0));
        }

        @Test
        void filterDropsLastMatchLeavesAListWithNoFilterAlone() {
            String bug = "X-Academy-Bug: lesson-03-bad-and-good-example-filter-drops-last-match";

            assertThat(page("", bug)).as("no filter").isEqualTo(new Page(ids(1, 10), 1, 10, 25, 3));
        }

        @Test
        void pageOffByOneStartsAPageOneBookEarlyFromThePageAfterTheFirst() {
            String bug = "X-Academy-Bug: lesson-03-page-off-by-one";

            assertThat(page("?page=4&size=7", bug)).as("page 4 at size 7")
                    .isEqualTo(new Page(ids(21, 25), 4, 7, 25, 4));
            assertThat(page("?page=2", bug)).as("page 2 at size 10").isEqualTo(new Page(ids(10, 19), 2, 10, 25, 3));
            assertThat(page("?size=7", bug)).as("page 1").isEqualTo(new Page(ids(1, 7), 1, 7, 25, 4));
        }

        @Test
        void lastPageDroppedCountsOnlyFullPages() {
            String bug = "X-Academy-Bug: lesson-03-last-page-dropped";

            assertThat(page("?page=4&size=7", bug)).as("page 4 at size 7")
                    .isEqualTo(new Page(List.of(), 4, 7, 25, 3));
            assertThat(page("?page=3&size=7", bug)).as("page 3 at size 7")
                    .isEqualTo(new Page(ids(15, 21), 3, 7, 25, 3));
            assertThat(page("?size=5", bug)).as("a size that divides 25").isEqualTo(new Page(ids(1, 5), 1, 5, 25, 5));
            assertThat(page("?author=Mira%20Ivanova", bug)).as("a filtered list shorter than a page")
                    .isEqualTo(new Page(List.of(), 1, 10, 4, 0));
        }

        @Test
        void totalIsPageCountCountsTheItemsOfThePage() {
            String bug = "X-Academy-Bug: lesson-03-total-is-page-count";

            assertThat(page("?page=4&size=7", bug)).as("page 4 at size 7")
                    .isEqualTo(new Page(ids(22, 25), 4, 7, 4, 4));
            assertThat(page("", bug)).as("the first page").isEqualTo(new Page(ids(1, 10), 1, 10, 10, 3));
        }

        @Test
        void h1OfLessonThreeNeverReadsTheSize() {
            String bug = "X-Academy-Bug: lesson-03-hidden-bug-1";

            assertThat(page("?page=4&size=7", bug)).as("page 4 at size 7")
                    .isEqualTo(new Page(List.of(), 4, 10, 25, 3));
            assertThat(page("?size=51", bug)).as("a size above 50").isEqualTo(new Page(ids(1, 10), 1, 10, 25, 3));
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-03-bad-and-good-example-filter-ignored",
                "lesson-03-bad-and-good-example-filter-drops-last-match", "lesson-03-page-off-by-one",
                "lesson-03-last-page-dropped", "lesson-03-total-is-page-count", "lesson-03-hidden-bug-1"})
        void theLessonThreeBugsLeaveEveryAnswerButTheListAlone(String bug) {
            for (String target : List.of("/shelf/books/1", "/shelf/books/3", "/shelf/books/999", "/shelf/books?page=0")) {
                ShelfResponse correct = get(target);

                assertAnswer(get(target, "X-Academy-Bug: " + bug), correct.status(), JSON, correct.bodyText());
            }
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-02-bad-and-good-example-wrong-title",
                "lesson-02-bad-and-good-example-author-empty",
                "lesson-02-isbn-dropped", "lesson-02-stock-as-string", "lesson-02-author-from-other-book",
                "lesson-02-hidden-bug-1"})
        void theLessonTwoBugsLeaveEveryOtherAnswerAlone(String bug) {
            for (String path : List.of("/shelf/books/1", "/shelf/books/2", "/shelf/books/4", "/shelf/books/999",
                    "/shelf/books")) {
                ShelfResponse correct = get(path);

                assertAnswer(get(path, "X-Academy-Bug: " + bug), correct.status(), JSON, correct.bodyText());
            }
        }

        @Test
        void notPersistedAnswersACreateItNeverKeeps() {
            ShelfResponse created = asAdmin("POST", "/shelf/books", VALID,
                    "X-Academy-Bug: lesson-04-bad-and-good-example-not-persisted");

            assertAnswer(created, 201, JSON, stored(26));
            assertThat(created.header("Location")).contains("http://localhost:8080/shelf/books/26");
            assertThat(get("/shelf/books/26").status()).as("status of the created book read back").isEqualTo(404);
        }

        @Test
        void notPersistedUsesUpTheIdOfTheBookItDropped() {
            asAdmin("POST", "/shelf/books", VALID, "X-Academy-Bug: lesson-04-bad-and-good-example-not-persisted");

            assertThat(asAdmin("POST", "/shelf/books", VALID).header("Location"))
                    .contains("http://localhost:8080/shelf/books/27");
        }

        @Test
        void tagsDroppedStoresTheBookWithoutTheTagsItAnswered() {
            ShelfResponse created = asAdmin("POST", "/shelf/books", VALID,
                    "X-Academy-Bug: lesson-04-bad-and-good-example-tags-dropped");

            assertAnswer(created, 201, JSON, stored(26));
            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26).replace("[\"oracles\"]", "[]"));
        }

        @Test
        void locationWrongIdLocatesTheBookBeforeTheNewOne() {
            ShelfResponse created = asAdmin("POST", "/shelf/books", VALID,
                    "X-Academy-Bug: lesson-04-location-wrong-id");

            assertAnswer(created, 201, JSON, stored(26));
            assertThat(created.header("Location")).contains("http://localhost:8080/shelf/books/25");
            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26));
        }

        @Test
        void titleTruncatedStoresTheFirstTwentyCharactersOfALongTitle() {
            String title = "Oracles in Practice";
            String longTitle = "Oracles in Practice, Second Edition";

            ShelfResponse created = asAdmin("POST", "/shelf/books", VALID.replace(title, longTitle),
                    "X-Academy-Bug: lesson-04-title-truncated");

            assertAnswer(created, 201, JSON, stored(26).replace(title, longTitle));
            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26).replace(title, "Oracles in Practice,"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"Oracles in Practice", "Oracles in Practice,"})
        void titleTruncatedKeepsATitleOfTwentyCharactersOrFewer(String title) {
            asAdmin("POST", "/shelf/books", VALID.replace("Oracles in Practice", title),
                    "X-Academy-Bug: lesson-04-title-truncated");

            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26).replace("Oracles in Practice", title));
        }

        @ParameterizedTest
        @CsvSource({"12.99, 13.00", "12.50, 13.00", "12.49, 12.00"})
        void priceRoundedStoresThePriceRoundedHalfUpToAWholeNumber(String sent, String kept) {
            ShelfResponse created = asAdmin("POST", "/shelf/books", VALID.replace("12.99", sent),
                    "X-Academy-Bug: lesson-04-price-rounded");

            assertAnswer(created, 201, JSON, stored(26).replace("12.99", sent));
            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26).replace("12.99", kept));
        }

        @Test
        void h1OfLessonFourAnswersACreateWith200() {
            ShelfResponse created = asAdmin("POST", "/shelf/books", VALID, "X-Academy-Bug: lesson-04-hidden-bug-1");

            assertAnswer(created, 200, JSON, stored(26));
            assertThat(created.header("Location")).contains("http://localhost:8080/shelf/books/26");
            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26));
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-04-bad-and-good-example-not-persisted",
                "lesson-04-bad-and-good-example-tags-dropped",
                "lesson-04-location-wrong-id", "lesson-04-title-truncated", "lesson-04-price-rounded",
                "lesson-04-hidden-bug-1"})
        void theLessonFourBugsLeaveEveryAnswerButTheCreateAlone(String bug) {
            for (String path : List.of("/shelf/books/1", "/shelf/books/3", "/shelf/books/999", "/shelf/books")) {
                ShelfResponse correct = get(path);

                assertAnswer(get(path, "X-Academy-Bug: " + bug), correct.status(), JSON, correct.bodyText());
            }
            assertAnswer(asAdmin("PUT", "/shelf/books/2", VALID, "X-Academy-Bug: " + bug), 200, JSON, stored(2));
            assertAnswer(get("/shelf/books/2"), 200, JSON, stored(2));
        }

        int createdWithTitle(String title, String bug) {
            return asAdmin("POST", "/shelf/books", VALID.replace("Oracles in Practice", title),
                    "X-Academy-Bug: " + bug).status();
        }

        int createdWithPrice(String price, String bug) {
            return asAdmin("POST", "/shelf/books", VALID.replace("12.99", price), "X-Academy-Bug: " + bug).status();
        }

        @ParameterizedTest
        @CsvSource({"0.00, 201", "-0.01, 400", "0.01, 201"})
        void priceZeroAcceptedTakesAPriceOfZero(String price, int status) {
            assertThat(createdWithPrice(price, "lesson-05-bad-and-good-example-price-zero-accepted"))
                    .as("price %s", price).isEqualTo(status);
        }

        @ParameterizedTest
        @CsvSource({"9999.99, 400", "9999.98, 201"})
        void priceMaxExclusiveRefusesTheHighestPrice(String price, int status) {
            assertThat(createdWithPrice(price, "lesson-05-bad-and-good-example-price-max-exclusive"))
                    .as("price %s", price).isEqualTo(status);
        }

        @Test
        void aLessonFiveRefusalStatesTheRuleAsTheShelfApiWritesIt() {
            ShelfResponse refused = asAdmin("POST", "/shelf/books", VALID.replace("12.99", "9999.99"),
                    "X-Academy-Bug: lesson-05-bad-and-good-example-price-max-exclusive");

            assertAnswer(refused, 400, JSON, "{\"error\":\"VALIDATION_FAILED\","
                    + "\"message\":\"The book has invalid fields.\",\"fields\":[{\"field\":\"price\","
                    + "\"message\":\"must be a number from 0.01 to 9999.99 with at most 2 decimals\"}]}");
        }

        @ParameterizedTest
        @CsvSource({"121, 201", "122, 400"})
        void titleMaxOffByOneTakesOneCharacterTooMany(int length, int status) {
            assertThat(createdWithTitle("A".repeat(length), "lesson-05-title-max-off-by-one"))
                    .as("%s characters", length)
                    .isEqualTo(status);
        }

        @ParameterizedTest
        @CsvSource(value = {"'', 201", "'   ', 400", "A, 201"})
        void titleEmptyAcceptedTakesTheEmptyTitleOnly(String title, int status) {
            assertThat(createdWithTitle(title, "lesson-05-title-empty-accepted"))
                    .as("title '%s'", title).isEqualTo(status);
        }

        @ParameterizedTest
        @CsvSource({"120, 400", "119, 201"})
        void titleMaxExclusiveRefusesTheLongestTitle(int length, int status) {
            assertThat(createdWithTitle("A".repeat(length), "lesson-05-title-max-exclusive"))
                    .as("%s characters", length)
                    .isEqualTo(status);
        }

        @ParameterizedTest
        @CsvSource(value = {"'   ', 201", "'', 400", "' ', 201"})
        void h1OfLessonFiveTakesATitleOfSpacesOnly(String title, int status) {
            assertThat(createdWithTitle(title, "lesson-05-hidden-bug-1")).as("title '%s'", title).isEqualTo(status);
        }

        @Test
        void h1OfLessonFiveJudgesALongTitleAfterTrimming() {
            assertThat(createdWithTitle(" " + "A".repeat(120) + " ", "lesson-05-hidden-bug-1"))
                    .as("120 letters in spaces")
                    .isEqualTo(201);
            assertThat(createdWithTitle("A".repeat(121), "lesson-05-hidden-bug-1")).as("121 letters").isEqualTo(400);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-05-bad-and-good-example-price-zero-accepted",
                "lesson-05-bad-and-good-example-price-max-exclusive", "lesson-05-title-max-off-by-one",
                "lesson-05-title-empty-accepted", "lesson-05-title-max-exclusive", "lesson-05-hidden-bug-1"})
        void theLessonFiveBugsChangeOnlyTheCreate(String bug) {
            for (String body : List.of(VALID.replace("Oracles in Practice", ""),
                    VALID.replace("Oracles in Practice", "   "), VALID.replace("Oracles in Practice", "A".repeat(120)),
                    VALID.replace("Oracles in Practice", "A".repeat(121)), VALID.replace("12.99", "0.00"),
                    VALID.replace("12.99", "9999.99"))) {
                int correct = asAdmin("PUT", "/shelf/books/2", body).status();

                assertThat(asAdmin("PUT", "/shelf/books/2", body, "X-Academy-Bug: " + bug).status())
                        .as("PUT %s", body).isEqualTo(correct);
            }
            assertThat(asAdmin("PATCH", "/shelf/books/2", "{\"title\":\"\"}", "X-Academy-Bug: " + bug).status())
                    .as("PATCH of an empty title").isEqualTo(400);
        }

        static final String RESET_BOOK_26 =
                "{\"id\":26,\"title\":null,\"author\":null,\"isbn\":null,\"price\":null,\"stock\":0,\"tags\":null}";

        @Test
        void softDeleteKeepsTheBookItAnswersAsDeleted() {
            ShelfResponse book = get("/shelf/books/2");

            assertStatusAlone(asAdmin("DELETE", "/shelf/books/2", "",
                    "X-Academy-Bug: lesson-06-bad-and-good-example-soft-delete"), 204);
            assertAnswer(get("/shelf/books/2"), 200, JSON, book.bodyText());
            assertThat(page("?size=50").total()).as("books in the list").isEqualTo(25);
        }

        @Test
        void deleteWrongIdRemovesThePreviousBookInsteadOfTheOneAsked() {
            asAdmin("POST", "/shelf/books", VALID);

            assertStatusAlone(asAdmin("DELETE", "/shelf/books/26", "",
                    "X-Academy-Bug: lesson-06-bad-and-good-example-delete-wrong-id"),
                    204);
            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26));
            assertThat(get("/shelf/books/25").status()).as("status of book 25").isEqualTo(404);
        }

        @Test
        void deleteWrongIdTakesThePreviousBookInIdOrder() {
            asAdmin("DELETE", "/shelf/books/24", "");

            asAdmin("DELETE", "/shelf/books/25", "", "X-Academy-Bug: lesson-06-bad-and-good-example-delete-wrong-id");

            assertThat(get("/shelf/books/25").status()).as("status of book 25").isEqualTo(200);
            assertThat(get("/shelf/books/23").status()).as("status of book 23").isEqualTo(404);
        }

        @Test
        void deleteWrongIdRemovesTheBookAskedWhenNoBookComesBeforeIt() {
            asAdmin("DELETE", "/shelf/books/1", "", "X-Academy-Bug: lesson-06-bad-and-good-example-delete-wrong-id");

            assertThat(get("/shelf/books/1").status()).as("status of book 1").isEqualTo(404);
            assertThat(get("/shelf/books/2").status()).as("status of book 2").isEqualTo(200);
        }

        @Test
        void patchAsPutAnswersEveryFieldThePatchDoesNotSendAsNull() {
            asAdmin("POST", "/shelf/books", VALID);

            assertAnswer(asAdmin("PATCH", "/shelf/books/26", "{\"stock\":0}",
                    "X-Academy-Bug: lesson-06-patch-as-put"), 200, JSON, RESET_BOOK_26);
            assertAnswer(get("/shelf/books/26", "X-Academy-Bug: lesson-06-patch-as-put"), 200, JSON, RESET_BOOK_26);
        }

        @Test
        void patchAsPutResetsTheFieldsOfBookOne() {
            asAdmin("PATCH", "/shelf/books/1", "{\"stock\":0}", "X-Academy-Bug: lesson-06-patch-as-put");

            assertAnswer(get("/shelf/books/1", "X-Academy-Bug: lesson-06-patch-as-put"), 200, JSON,
                    RESET_BOOK_26.replace("26", "1"));
        }

        @Test
        void patchAsPutAnswersAHeadOfAResetBookWithoutABody() {
            asAdmin("PATCH", "/shelf/books/1", "{\"stock\":0}", "X-Academy-Bug: lesson-06-patch-as-put");

            ShelfResponse head = send("HEAD", "/shelf/books/1", "", "X-Academy-Bug: lesson-06-patch-as-put");

            assertThat(head.status()).as("status").isEqualTo(200);
            assertThat(head.body()).as("body").isEmpty();
        }

        @Test
        void patchAsPutLeavesTheBookAsStoredForARequestWithoutTheBug() {
            asAdmin("POST", "/shelf/books", VALID);

            asAdmin("PATCH", "/shelf/books/26", "{\"stock\":0}", "X-Academy-Bug: lesson-06-patch-as-put");

            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26).replace("\"stock\":3", "\"stock\":0"));
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {"POST|/shelf/reset|''", "PUT|/shelf/books/2|" + VALID,
                "PATCH|/shelf/books/2|{\"stock\":0}"})
        void patchAsPutForgetsWhatItResetWhenTheBookIsWrittenAgain(String method, String path, String body) {
            asAdmin("PATCH", "/shelf/books/2", "{\"price\":1.00}", "X-Academy-Bug: lesson-06-patch-as-put");

            asAdmin(method, path, body);

            assertThat(get("/shelf/books/2", "X-Academy-Bug: lesson-06-patch-as-put").bodyText())
                    .as("book 2 after %s %s", method, path).doesNotContain("null");
        }

        @Test
        void patchAsPutForgetsWhatItResetWhenTheBookIsDeleted() {
            asAdmin("POST", "/shelf/books", VALID);
            asAdmin("PATCH", "/shelf/books/26", "{\"stock\":0}", "X-Academy-Bug: lesson-06-patch-as-put");

            asAdmin("DELETE", "/shelf/books/26", "");
            send("POST", "/shelf/reset", "");
            asAdmin("POST", "/shelf/books", VALID);

            assertAnswer(get("/shelf/books/26", "X-Academy-Bug: lesson-06-patch-as-put"), 200, JSON, stored(26));
        }

        @Test
        void patchNotSavedStoresNothingOfTheChangeItAnswers() {
            asAdmin("POST", "/shelf/books", VALID);

            assertAnswer(asAdmin("PATCH", "/shelf/books/26", "{\"stock\":0}",
                    "X-Academy-Bug: lesson-06-patch-not-saved"),
                    200, JSON, stored(26).replace("\"stock\":3", "\"stock\":0"));
            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26));
        }

        @Test
        void patchIgnoresZeroKeepsTheStockWhenZeroIsSent() {
            asAdmin("POST", "/shelf/books", VALID);

            assertAnswer(asAdmin("PATCH", "/shelf/books/26", "{\"stock\":0}",
                    "X-Academy-Bug: lesson-06-patch-ignores-zero"), 200, JSON, stored(26));
            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26));
        }

        @Test
        void patchIgnoresZeroStoresAStockThatIsNotZero() {
            asAdmin("POST", "/shelf/books", VALID);

            asAdmin("PATCH", "/shelf/books/26", "{\"stock\":4}", "X-Academy-Bug: lesson-06-patch-ignores-zero");

            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26).replace("\"stock\":3", "\"stock\":4"));
        }

        @Test
        void patchTagsAppendedAddsTheSentTagsToTheStoredOnes() {
            asAdmin("POST", "/shelf/books", VALID);
            String appended = stored(26).replace("[\"oracles\"]", "[\"oracles\",\"oracles\"]");

            assertAnswer(asAdmin("PATCH", "/shelf/books/26", "{\"tags\":[\"oracles\"]}",
                    "X-Academy-Bug: lesson-06-patch-tags-appended"), 200, JSON, appended);
            assertAnswer(get("/shelf/books/26"), 200, JSON, appended);
        }

        @Test
        void patchTagsAppendedKeepsTheTagsWhenNoneAreSent() {
            asAdmin("POST", "/shelf/books", VALID);

            asAdmin("PATCH", "/shelf/books/26", "{\"stock\":0}", "X-Academy-Bug: lesson-06-patch-tags-appended");

            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26).replace("\"stock\":3", "\"stock\":0"));
        }

        @Test
        void h1OfLessonSixEmptiesTheTagsOfAPatchThatSendsNone() {
            asAdmin("POST", "/shelf/books", VALID);
            String emptied = stored(26).replace("\"stock\":3", "\"stock\":0").replace("[\"oracles\"]", "[]");

            assertAnswer(asAdmin("PATCH", "/shelf/books/26", "{\"stock\":0}",
                    "X-Academy-Bug: lesson-06-hidden-bug-1"), 200, JSON, emptied);
            assertAnswer(get("/shelf/books/26"), 200, JSON, emptied);
        }

        @Test
        void h1OfLessonSixStoresTheTagsAPatchSends() {
            asAdmin("POST", "/shelf/books", VALID);

            asAdmin("PATCH", "/shelf/books/26", "{\"tags\":[\"sent\"]}", "X-Academy-Bug: lesson-06-hidden-bug-1");

            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26).replace("[\"oracles\"]", "[\"sent\"]"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-06-bad-and-good-example-soft-delete",
                "lesson-06-bad-and-good-example-delete-wrong-id",
                "lesson-06-patch-as-put", "lesson-06-patch-not-saved", "lesson-06-patch-ignores-zero",
                "lesson-06-patch-tags-appended", "lesson-06-hidden-bug-1"})
        void theLessonSixBugsChangeOnlyUpdatesAndDeletes(String bug) {
            for (String path : List.of("/shelf/books/1", "/shelf/books/3", "/shelf/books/999", "/shelf/books")) {
                ShelfResponse correct = get(path);

                assertAnswer(get(path, "X-Academy-Bug: " + bug), correct.status(), JSON, correct.bodyText());
            }
            assertAnswer(asAdmin("POST", "/shelf/books", VALID, "X-Academy-Bug: " + bug), 201, JSON, stored(26));
            assertAnswer(asAdmin("PUT", "/shelf/books/26", VALID, "X-Academy-Bug: " + bug), 200, JSON, stored(26));
        }

        @Test
        void readerCanDeleteAcceptsADeleteByAReader() {
            ShelfResponse response =
                    bookWriteBy("reader", "DELETE", "lesson-07-bad-and-good-example-reader-can-delete");

            assertThat(response.status()).as("status of DELETE /shelf/books/2 by a reader").isEqualTo(204);
        }

        @Test
        void readerCanDeleteRemovesTheBookAReaderDeletes() {
            bookWriteBy("reader", "DELETE", "lesson-07-bad-and-good-example-reader-can-delete");

            ShelfResponse response = get("/shelf/books/2");

            assertThat(response.status()).as("status of book 2 after a reader deleted it").isEqualTo(404);
        }

        @Test
        void anonymousCanDeleteAcceptsADeleteWithoutAHeader() {
            ShelfResponse response =
                    bookWriteBy("nobody", "DELETE", "lesson-07-bad-and-good-example-anonymous-can-delete");

            assertThat(response.status()).as("status of DELETE /shelf/books/2 without a header").isEqualTo(204);
        }

        @Test
        void anonymousCanDeleteRemovesTheBookADeleteWithoutAHeaderNames() {
            bookWriteBy("nobody", "DELETE", "lesson-07-bad-and-good-example-anonymous-can-delete");

            ShelfResponse response = get("/shelf/books/2");

            assertThat(response.status()).as("status of book 2 after a delete without a header").isEqualTo(404);
        }

        @Test
        void readerCanCreateAnswersACreateByAReaderWithTheStoredBook() {
            assertAnswer(bookWriteBy("reader", "POST", "lesson-07-reader-can-create"), 201, JSON, stored(26));
        }

        @Test
        void readerCanCreateStoresTheBookAReaderCreates() {
            bookWriteBy("reader", "POST", "lesson-07-reader-can-create");

            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26));
        }

        @Test
        void anonymousGets403AnswersACreateWithoutAHeaderAsForbidden() {
            assertAnswer(bookWriteBy("nobody", "POST", "lesson-07-anonymous-gets-403"), 403, JSON,
                    TokenCheck.FORBIDDEN);
        }

        @Test
        void invalidTokenGets403TakesATokenTheShelfDidNotIssueAsAReader() {
            assertAnswer(bookWriteBy("unknown", "POST", "lesson-07-invalid-token-gets-403"), 403, JSON,
                    TokenCheck.FORBIDDEN);
        }

        @Test
        void invalidTokenGets403TakesAnExpiredTokenAsAReader() {
            MovableClock clock = new MovableClock();
            Tokens expiring = new Tokens(clock);
            ShelfApi api = new ShelfApi(new Shelf(), expiring, CLOCK);
            String token = expiring.issue(TokensTest.ADMIN);
            clock.now = clock.now.plus(Tokens.EXPIRES_IN);

            ShelfResponse response = api.answer(new ShelfRequest("POST", "/shelf/books", "",
                    Map.of("Host", List.of("localhost:8080"), "Authorization", List.of("Bearer " + token),
                            "X-Academy-Bug", List.of("lesson-07-invalid-token-gets-403")),
                    VALID.getBytes(StandardCharsets.UTF_8)));

            assertAnswer(response, 403, JSON, TokenCheck.FORBIDDEN);
        }

        @Test
        void h1AnswersACreateWithoutAHeaderWithTheStoredBook() {
            assertAnswer(bookWriteBy("nobody", "POST", "lesson-07-hidden-bug-1"), 201, JSON, stored(26));
        }

        @Test
        void h1StoresTheBookACreateWithoutAHeaderSends() {
            bookWriteBy("nobody", "POST", "lesson-07-hidden-bug-1");

            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26));
        }

        @ParameterizedTest(name = "{0}: {1} by {2} -> {3}")
        @CsvSource({
                "lesson-07-bad-and-good-example-reader-can-delete, DELETE, nobody, 401",
                "lesson-07-bad-and-good-example-reader-can-delete, DELETE, unknown, 401",
                "lesson-07-bad-and-good-example-reader-can-delete, POST, reader, 403",
                "lesson-07-bad-and-good-example-reader-can-delete, POST, nobody, 401",
                "lesson-07-bad-and-good-example-anonymous-can-delete, DELETE, reader, 403",
                "lesson-07-bad-and-good-example-anonymous-can-delete, DELETE, unknown, 401",
                "lesson-07-bad-and-good-example-anonymous-can-delete, DELETE, unschemed, 401",
                "lesson-07-bad-and-good-example-anonymous-can-delete, POST, nobody, 401",
                "lesson-07-reader-can-create, POST, nobody, 401", "lesson-07-reader-can-create, POST, unknown, 401",
                "lesson-07-reader-can-create, DELETE, reader, 403",
                "lesson-07-anonymous-gets-403, POST, reader, 403", "lesson-07-anonymous-gets-403, POST, unknown, 401",
                "lesson-07-anonymous-gets-403, POST, unschemed, 401",
                "lesson-07-anonymous-gets-403, DELETE, nobody, 401",
                "lesson-07-invalid-token-gets-403, POST, nobody, 401",
                "lesson-07-invalid-token-gets-403, POST, unschemed, 401",
                "lesson-07-invalid-token-gets-403, POST, reader, 403",
                "lesson-07-invalid-token-gets-403, DELETE, unknown, 401",
                "lesson-07-hidden-bug-1, POST, reader, 403", "lesson-07-hidden-bug-1, POST, unknown, 401",
                "lesson-07-hidden-bug-1, POST, unschemed, 401", "lesson-07-hidden-bug-1, DELETE, nobody, 401"
        })
        void theLessonSevenBugsLeaveEveryOtherBookWriteAsTheCorrectBuildAnswersIt(String bug, String method,
                                                                               String caller, int status) {
            ShelfResponse response = bookWriteBy(caller, method, bug);

            assertThat(response.status()).as("status of %s by %s under %s", method, caller, bug).isEqualTo(status);
        }

        @ParameterizedTest(name = "{0}: {1} by {2} keeps book 2")
        @CsvSource({
                "lesson-07-bad-and-good-example-reader-can-delete, DELETE, nobody, 401",
                "lesson-07-bad-and-good-example-reader-can-delete, DELETE, unknown, 401",
                "lesson-07-bad-and-good-example-reader-can-delete, POST, reader, 403",
                "lesson-07-bad-and-good-example-reader-can-delete, POST, nobody, 401",
                "lesson-07-bad-and-good-example-anonymous-can-delete, DELETE, reader, 403",
                "lesson-07-bad-and-good-example-anonymous-can-delete, DELETE, unknown, 401",
                "lesson-07-bad-and-good-example-anonymous-can-delete, DELETE, unschemed, 401",
                "lesson-07-bad-and-good-example-anonymous-can-delete, POST, nobody, 401",
                "lesson-07-reader-can-create, POST, nobody, 401", "lesson-07-reader-can-create, POST, unknown, 401",
                "lesson-07-reader-can-create, DELETE, reader, 403",
                "lesson-07-anonymous-gets-403, POST, reader, 403", "lesson-07-anonymous-gets-403, POST, unknown, 401",
                "lesson-07-anonymous-gets-403, POST, unschemed, 401",
                "lesson-07-anonymous-gets-403, DELETE, nobody, 401",
                "lesson-07-invalid-token-gets-403, POST, nobody, 401",
                "lesson-07-invalid-token-gets-403, POST, unschemed, 401",
                "lesson-07-invalid-token-gets-403, POST, reader, 403",
                "lesson-07-invalid-token-gets-403, DELETE, unknown, 401",
                "lesson-07-hidden-bug-1, POST, reader, 403", "lesson-07-hidden-bug-1, POST, unknown, 401",
                "lesson-07-hidden-bug-1, POST, unschemed, 401", "lesson-07-hidden-bug-1, DELETE, nobody, 401"
        })
        void theLessonSevenBugsKeepBookTwoAfterEveryOtherBookWrite(String bug, String method, String caller,
                                                                  int status) {
            bookWriteBy(caller, method, bug);

            ShelfResponse response = get("/shelf/books/2");

            assertThat(response.status())
                    .as("status of book 2 after a %s by %s that the bug-free Shelf answers %s, under %s", method,
                            caller, status, bug)
                    .isEqualTo(200);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-07-bad-and-good-example-reader-can-delete",
                "lesson-07-bad-and-good-example-anonymous-can-delete", "lesson-07-reader-can-create",
                "lesson-07-anonymous-gets-403", "lesson-07-invalid-token-gets-403", "lesson-07-hidden-bug-1"})
        void theLessonSevenBugsLeaveBookOneAlone(String bug) {
            ShelfResponse correct = get("/shelf/books/1");

            ShelfResponse response = get("/shelf/books/1", "X-Academy-Bug: " + bug);

            assertAnswer(response, correct.status(), JSON, correct.bodyText());
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-07-bad-and-good-example-reader-can-delete",
                "lesson-07-bad-and-good-example-anonymous-can-delete", "lesson-07-reader-can-create",
                "lesson-07-anonymous-gets-403", "lesson-07-invalid-token-gets-403", "lesson-07-hidden-bug-1"})
        void theLessonSevenBugsLeaveTheBookListAlone(String bug) {
            ShelfResponse correct = get("/shelf/books");

            ShelfResponse response = get("/shelf/books", "X-Academy-Bug: " + bug);

            assertAnswer(response, correct.status(), JSON, correct.bodyText());
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-07-bad-and-good-example-reader-can-delete",
                "lesson-07-bad-and-good-example-anonymous-can-delete", "lesson-07-reader-can-create",
                "lesson-07-anonymous-gets-403", "lesson-07-invalid-token-gets-403", "lesson-07-hidden-bug-1"})
        void theLessonSevenBugsStillAskForATokenToReplaceABook(String bug) {
            ShelfResponse response = send("PUT", "/shelf/books/2", VALID, HOST, "X-Academy-Bug: " + bug);

            assertAnswer(response, 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-07-bad-and-good-example-reader-can-delete",
                "lesson-07-bad-and-good-example-anonymous-can-delete", "lesson-07-reader-can-create",
                "lesson-07-anonymous-gets-403", "lesson-07-invalid-token-gets-403", "lesson-07-hidden-bug-1"})
        void theLessonSevenBugsStillForbidAReaderToPatchABook(String bug) {
            ShelfResponse response =
                    signedInAs(user("reader"), "PATCH", "/shelf/books/2", "{}", "X-Academy-Bug: " + bug);

            assertAnswer(response, 403, JSON, TokenCheck.FORBIDDEN);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-07-bad-and-good-example-reader-can-delete",
                "lesson-07-bad-and-good-example-anonymous-can-delete", "lesson-07-reader-can-create",
                "lesson-07-anonymous-gets-403", "lesson-07-invalid-token-gets-403", "lesson-07-hidden-bug-1"})
        void theLessonSevenBugsStillAskForATokenToListOrders(String bug) {
            ShelfResponse response = send("GET", "/shelf/orders", "", HOST, "X-Academy-Bug: " + bug);

            assertAnswer(response, 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-07-bad-and-good-example-reader-can-delete",
                "lesson-07-bad-and-good-example-anonymous-can-delete", "lesson-07-reader-can-create",
                "lesson-07-anonymous-gets-403", "lesson-07-invalid-token-gets-403", "lesson-07-hidden-bug-1"})
        void theLessonSevenBugsStillRefuseAnOrderWithATokenTheShelfDidNotIssue(String bug) {
            ShelfResponse response = send("POST", "/shelf/orders", Ordering.SEVEN_TIMES_FIVE, HOST,
                    "Authorization: Bearer x", "X-Academy-Bug: " + bug);

            assertAnswer(response, 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-07-bad-and-good-example-reader-can-delete",
                "lesson-07-bad-and-good-example-anonymous-can-delete", "lesson-07-reader-can-create",
                "lesson-07-anonymous-gets-403", "lesson-07-invalid-token-gets-403", "lesson-07-hidden-bug-1"})
        void theLessonSevenBugsLetAnAdminCreateABook(String bug) {
            ShelfResponse response = asAdmin("POST", "/shelf/books", VALID, "X-Academy-Bug: " + bug);

            assertAnswer(response, 201, JSON, stored(26));
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-07-bad-and-good-example-reader-can-delete",
                "lesson-07-bad-and-good-example-anonymous-can-delete", "lesson-07-reader-can-create",
                "lesson-07-anonymous-gets-403", "lesson-07-invalid-token-gets-403", "lesson-07-hidden-bug-1"})
        void theLessonSevenBugsLetAnAdminDeleteABook(String bug) {
            String bugHeader ="X-Academy-Bug: " + bug;
            asAdmin("POST", "/shelf/books", VALID, bugHeader);

            ShelfResponse response = asAdmin("DELETE", "/shelf/books/26", "", bugHeader);

            assertStatusAlone(response, 204);
        }

        @Test
        void priceAsStringAnswersThePriceOfBookOneAsText() {
            assertAnswer(get("/shelf/books/1", "X-Academy-Bug: lesson-08-bad-and-good-example-price-as-string"), 200,
                    JSON, BOOK_1.replace("\"price\":24.50", "\"price\":\"24.50\""));
        }

        @Test
        void idMissingAnswersBookOneWithoutItsId() {
            assertAnswer(get("/shelf/books/1", "X-Academy-Bug: lesson-08-bad-and-good-example-id-missing"), 200, JSON,
                    BOOK_1.replace("\"id\":1,", ""));
        }

        @Test
        void totalAsStringWritesTheTotalOfAPageAsText() {
            String correct = get("/shelf/books?page=2&size=7").bodyText();
            assertThat(correct).as("the correct page").endsWith("\"total\":25,\"totalPages\":4}");

            ShelfResponse response = get("/shelf/books?page=2&size=7", "X-Academy-Bug: lesson-08-total-as-string");

            assertAnswer(response, 200, JSON, correct.replace("\"total\":25,", "\"total\":\"25\","));
        }

        @Test
        void itemMissingIsbnLeavesTheIsbnOutOfTheThirdItemOfAPage() {
            String correct = get("/shelf/books?page=2&size=7").bodyText();
            assertThat(correct).as("the correct page").contains("\"isbn\":\"9780000000010\",");

            ShelfResponse response = get("/shelf/books?page=2&size=7",
                    "X-Academy-Bug: lesson-08-item-missing-isbn");

            assertAnswer(response, 200, JSON, correct.replace("\"isbn\":\"9780000000010\",", ""));
        }

        @ParameterizedTest
        @ValueSource(strings = {"?size=2", "?author=Nobody", "?page=3&size=12"})
        void itemMissingIsbnLeavesAPageOfFewerThanThreeBooksAlone(String query) {
            String correct = get("/shelf/books" + query).bodyText();

            assertAnswer(get("/shelf/books" + query, "X-Academy-Bug: lesson-08-item-missing-isbn"), 200, JSON,
                    correct);
        }

        @Test
        void tagsNullWritesNullForTheTagsOfEveryItem() {
            String correct = get("/shelf/books?size=3").bodyText();
            String nulled = correct.replace("[\"testing\",\"craft\"]", "null").replace("[\"automation\"]", "null")
                    .replace("[\"test-design\"]", "null");

            assertAnswer(get("/shelf/books?size=3", "X-Academy-Bug: lesson-08-tags-null"), 200, JSON, nulled);
        }

        @Test
        void h1OfLessonEightWritesEveryIsbnOfAPageWithHyphens() {
            String correct = get("/shelf/books?page=4&size=3").bodyText();
            String hyphenated = correct.replace("\"9780000000010\"", "\"978-0-00-000001-0\"")
                    .replace("\"9780000000011\"", "\"978-0-00-000001-1\"")
                    .replace("\"9780000000012\"", "\"978-0-00-000001-2\"");

            assertAnswer(get("/shelf/books?page=4&size=3", "X-Academy-Bug: lesson-08-hidden-bug-1"), 200, JSON,
                    hyphenated);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-bad-and-good-example-price-as-string",
                "lesson-08-bad-and-good-example-id-missing"})
        void theLessonEightPairBugsLeaveTheListAlone(String bug) {
            String correct = get("/shelf/books").bodyText();

            assertAnswer(get("/shelf/books", "X-Academy-Bug: " + bug), 200, JSON, correct);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-total-as-string", "lesson-08-item-missing-isbn", "lesson-08-tags-null",
                "lesson-08-hidden-bug-1"})
        void theLessonEightExerciseBugsLeaveBookOneAlone(String bug) {
            assertAnswer(get("/shelf/books/1", "X-Academy-Bug: " + bug), 200, JSON, BOOK_1);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-bad-and-good-example-price-as-string",
                "lesson-08-bad-and-good-example-id-missing",
                "lesson-08-total-as-string", "lesson-08-item-missing-isbn", "lesson-08-tags-null",
                "lesson-08-hidden-bug-1"})
        void theLessonEightSchemaBugsLeaveBookTwoAlone(String bug) {
            ShelfResponse correct = get("/shelf/books/2");

            ShelfResponse response = get("/shelf/books/2", "X-Academy-Bug: " + bug);

            assertAnswer(response, correct.status(), JSON, correct.bodyText());
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-bad-and-good-example-price-as-string",
                "lesson-08-bad-and-good-example-id-missing",
                "lesson-08-total-as-string", "lesson-08-item-missing-isbn", "lesson-08-tags-null",
                "lesson-08-hidden-bug-1"})
        void theLessonEightSchemaBugsLeaveBookThreeAlone(String bug) {
            ShelfResponse correct = get("/shelf/books/3");

            ShelfResponse response = get("/shelf/books/3", "X-Academy-Bug: " + bug);

            assertAnswer(response, correct.status(), JSON, correct.bodyText());
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-bad-and-good-example-price-as-string",
                "lesson-08-bad-and-good-example-id-missing",
                "lesson-08-total-as-string", "lesson-08-item-missing-isbn", "lesson-08-tags-null",
                "lesson-08-hidden-bug-1"})
        void theLessonEightSchemaBugsLeaveAMissingBookAlone(String bug) {
            ShelfResponse correct = get("/shelf/books/999");

            ShelfResponse response = get("/shelf/books/999", "X-Academy-Bug: " + bug);

            assertAnswer(response, correct.status(), JSON, correct.bodyText());
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-bad-and-good-example-price-as-string",
                "lesson-08-bad-and-good-example-id-missing",
                "lesson-08-total-as-string", "lesson-08-item-missing-isbn", "lesson-08-tags-null",
                "lesson-08-hidden-bug-1"})
        void theLessonEightSchemaBugsLeaveAnInvalidPageAlone(String bug) {
            ShelfResponse correct = get("/shelf/books?page=0");

            ShelfResponse response = get("/shelf/books?page=0", "X-Academy-Bug: " + bug);

            assertAnswer(response, correct.status(), JSON, correct.bodyText());
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-bad-and-good-example-price-as-string",
                "lesson-08-bad-and-good-example-id-missing",
                "lesson-08-total-as-string", "lesson-08-item-missing-isbn", "lesson-08-tags-null",
                "lesson-08-hidden-bug-1"})
        void theLessonEightSchemaBugsLetAnAdminCreateABook(String bug) {
            ShelfResponse response = asAdmin("POST", "/shelf/books", VALID, "X-Academy-Bug: " + bug);

            assertAnswer(response, 201, JSON, stored(26));
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-bad-and-good-example-price-as-string",
                "lesson-08-bad-and-good-example-id-missing",
                "lesson-08-total-as-string", "lesson-08-item-missing-isbn", "lesson-08-tags-null",
                "lesson-08-hidden-bug-1"})
        void theLessonEightSchemaBugsStillAskForATokenToCreateABook(String bug) {
            ShelfResponse response = send("POST", "/shelf/books", VALID, HOST, "X-Academy-Bug: " + bug);

            assertAnswer(response, 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-bad-and-good-example-price-as-string",
                "lesson-08-bad-and-good-example-id-missing",
                "lesson-08-total-as-string", "lesson-08-item-missing-isbn", "lesson-08-tags-null",
                "lesson-08-hidden-bug-1"})
        void theLessonEightSchemaBugsLeavePlacingAnOrderAlone(String bug) {
            ShelfResponse response = signedInAs(user("reader"), "POST", "/shelf/orders", Ordering.SEVEN_TIMES_FIVE,
                    "X-Academy-Bug: " + bug);

            assertAnswer(response, 201, JSON, Ordering.PLACED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-bad-and-good-example-price-as-string",
                "lesson-08-bad-and-good-example-id-missing",
                "lesson-08-total-as-string", "lesson-08-item-missing-isbn", "lesson-08-tags-null",
                "lesson-08-hidden-bug-1"})
        void theLessonEightSchemaBugsLeaveReadingAnOrderAlone(String bug) {
            String bugHeader ="X-Academy-Bug: " + bug;
            signedInAs(user("reader"), "POST", "/shelf/orders", Ordering.SEVEN_TIMES_FIVE, bugHeader);

            ShelfResponse response = signedInAs(user("reader"), "GET", "/shelf/orders/1", "", bugHeader);

            assertAnswer(response, 200, JSON, Ordering.PLACED);
        }

        @ParameterizedTest
        @CsvSource({"18, 4, 50.00, 0.00, 50.00", "7, 5, 55.75, 5.58, 50.17", "4, 5, 49.95, 0.00, 49.95"})
        void h2DiscountsOnlyASubtotalOfMoreThan50(String bookId, String quantity, String subtotal, String discount,
                                                  String total) {
            ShelfResponse response = orderUnder("lesson-08-hidden-bug-2",
                    Ordering.lines(Ordering.line(bookId, quantity)));

            assertThat(response.bodyText()).as("amounts of %s copies of book %s", quantity, bookId)
                    .contains("\"subtotal\":" + subtotal + ",\"discount\":" + discount + ",\"total\":" + total);
        }

        @Test
        void h3PricesEveryLineAsOneCopy() {
            assertAnswer(orderUnder("lesson-08-hidden-bug-3", Ordering.lines(Ordering.line("4", "2"))), 201, JSON,
                    "{\"id\":1,\"owner\":\"reader\",\"lines\":[{\"bookId\":4,\"quantity\":2,\"unitPrice\":9.99,"
                            + "\"lineTotal\":9.99}],\"subtotal\":9.99,\"discount\":0.00,\"total\":9.99,"
                            + "\"status\":\"PLACED\"}");
        }

        @Test
        void h3LowersTheStockByTheWholeQuantity() {
            orderUnder("lesson-08-hidden-bug-3", Ordering.lines(Ordering.line("4", "2")));

            assertThat(stockOf(4))
                    .as("stock of book 4 after an order of 2 copies under lesson-08-hidden-bug-3").isEqualTo(98);
        }

        @Test
        void h4CutsTheDiscountOffAfterTwoDecimals() {
            assertAnswer(orderUnder("lesson-08-hidden-bug-4", Ordering.SEVEN_TIMES_FIVE), 201, JSON,
                    Ordering.PLACED.replace("\"discount\":5.58,\"total\":50.17", "\"discount\":5.57,\"total\":50.18"));
        }

        @Test
        void h5CountsOnlyTheFirstLineInTheSubtotal() {
            String twoLines = Ordering.lines(Ordering.line("4", "1"), Ordering.line("7", "1"));

            assertAnswer(orderUnder("lesson-08-hidden-bug-5", twoLines), 201, JSON,
                    "{\"id\":1,\"owner\":\"reader\",\"lines\":[{\"bookId\":4,\"quantity\":1,\"unitPrice\":9.99,"
                            + "\"lineTotal\":9.99},{\"bookId\":7,\"quantity\":1,\"unitPrice\":11.15,"
                            + "\"lineTotal\":11.15}],\"subtotal\":9.99,\"discount\":0.00,\"total\":9.99,"
                            + "\"status\":\"PLACED\"}");
        }

        @Test
        void h6AnswersAPlacedOrderAsTheCorrectBuildDoes() {
            assertAnswer(orderUnder("lesson-08-hidden-bug-6", Ordering.SEVEN_TIMES_FIVE), 201, JSON, Ordering.PLACED);
        }

        @Test
        void h6LowersNoStockWhenAnOrderIsPlaced() {
            orderUnder("lesson-08-hidden-bug-6", Ordering.SEVEN_TIMES_FIVE);

            assertThat(stockOf(7))
                    .as("stock of book 7 after an order of 5 copies under lesson-08-hidden-bug-6").isEqualTo(40);
        }

        @Test
        void h7PlacesAnOrderBeyondTheStock() {
            assertAnswer(orderUnder("lesson-08-hidden-bug-7", Ordering.lines(Ordering.line("5", "2"))), 201, JSON,
                    "{\"id\":1,\"owner\":\"reader\",\"lines\":[{\"bookId\":5,\"quantity\":2,\"unitPrice\":25.00,"
                            + "\"lineTotal\":50.00}],\"subtotal\":50.00,\"discount\":5.00,\"total\":45.00,"
                            + "\"status\":\"PLACED\"}");
        }

        @Test
        void h7TakesTheStockBelowZeroForAnOrderBeyondIt() {
            orderUnder("lesson-08-hidden-bug-7", Ordering.lines(Ordering.line("5", "2")));

            assertThat(stockOf(5))
                    .as("stock of book 5 after an order of 2 copies under lesson-08-hidden-bug-7").isEqualTo(-1);
        }

        @Test
        void h8AnswersAPlacedOrderAsTheCorrectBuildDoes() {
            assertAnswer(orderUnder("lesson-08-hidden-bug-8", Ordering.SEVEN_TIMES_FIVE), 201, JSON, Ordering.PLACED);
        }

        @Test
        void h8LowersTheStockByTwiceTheQuantity() {
            orderUnder("lesson-08-hidden-bug-8", Ordering.SEVEN_TIMES_FIVE);

            assertThat(stockOf(7))
                    .as("stock of book 7 after an order of 5 copies under lesson-08-hidden-bug-8").isEqualTo(30);
        }

        @Test
        void h9StillRefusesAnOrderBeyondTheStock() {
            String refused = Ordering.lines(Ordering.line("4", "1"), Ordering.line("2", "4"));

            assertAnswer(orderUnder("lesson-08-hidden-bug-9", refused), 409, JSON, Ordering.outOfStock(2));
        }

        @Test
        void h9LowersEveryBookThatFitsWhenAnOrderIsRefused() {
            orderUnder("lesson-08-hidden-bug-9", Ordering.lines(Ordering.line("4", "1"), Ordering.line("2", "4")));

            assertThat(stockOf(4)).as("stock of book 4, which fits, after a refused order under lesson-08-hidden-bug-9")
                    .isEqualTo(99);
        }

        @Test
        void h9LowersNoBookThatDoesNotFitWhenAnOrderIsRefused() {
            orderUnder("lesson-08-hidden-bug-9", Ordering.lines(Ordering.line("4", "1"), Ordering.line("2", "4")));

            assertThat(stockOf(2))
                    .as("stock of book 2, which does not fit, after a refused order under lesson-08-hidden-bug-9")
                    .isEqualTo(3);
        }

        @Test
        void hiddenBug14LowersTheStockAgainEachTimeTheOwnerReadsTheOrder() {
            String bugHeader = "X-Academy-Bug: lesson-08-hidden-bug-14";
            orderUnder("lesson-08-hidden-bug-14", Ordering.SEVEN_TIMES_FIVE);

            signedInAs(TokensTest.READER, "GET", "/shelf/orders/1", "", bugHeader);
            signedInAs(TokensTest.READER, "GET", "/shelf/orders/1", "", bugHeader);

            assertThat(stockOf(7))
                    .as("stock of book 7 after its order of 5 copies is read twice under lesson-08-hidden-bug-14")
                    .isEqualTo(25);
        }

        @Test
        void hiddenBug14AnswersTheOwnersReadAsTheCorrectBuildDoes() {
            orderUnder("lesson-08-hidden-bug-14", Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = signedInAs(TokensTest.READER, "GET", "/shelf/orders/1", "",
                    "X-Academy-Bug: lesson-08-hidden-bug-14");

            assertAnswer(response, 200, JSON, Ordering.PLACED);
        }

        @Test
        void hiddenBug14LowersNoStockWhenAnAdminReadsTheOrder() {
            orderUnder("lesson-08-hidden-bug-14", Ordering.SEVEN_TIMES_FIVE);

            signedInAs(TokensTest.ADMIN, "GET", "/shelf/orders/1", "", "X-Academy-Bug: lesson-08-hidden-bug-14");

            assertThat(stockOf(7))
                    .as("stock of book 7 after an admin reads its order of 5 copies under lesson-08-hidden-bug-14")
                    .isEqualTo(35);
        }

        @Test
        void h10LetsAnyoneReadAnyOrder() {
            placeTheSpecsExampleAs(TokensTest.READER);

            ShelfResponse response =
                    signedInAs(TokensTest.READER2, "GET", "/shelf/orders/1", "",
                            "X-Academy-Bug: lesson-08-hidden-bug-10");

            assertAnswer(response, 200, JSON, Ordering.PLACED);
        }

        @Test
        void h10StillAnswersAMissingOrderAsNotFound() {
            placeTheSpecsExampleAs(TokensTest.READER);

            ShelfResponse response =
                    signedInAs(TokensTest.READER2, "GET", "/shelf/orders/2", "",
                            "X-Academy-Bug: lesson-08-hidden-bug-10");

            assertAnswer(response, 404, JSON, OneOrder.MISSING.replace("id 1", "id 2"));
        }

        @Test
        void h11AnswersAnotherUsersOrderAsForbidden() {
            placeTheSpecsExampleAs(TokensTest.READER);

            ShelfResponse response =
                    signedInAs(TokensTest.READER2, "GET", "/shelf/orders/1", "",
                            "X-Academy-Bug: lesson-08-hidden-bug-11");

            assertAnswer(response, 403, JSON, "{\"error\":\"FORBIDDEN\",\"message\":\"You may not read this order.\"}");
        }

        @Test
        void h11StillAnswersAMissingOrderAsNotFound() {
            placeTheSpecsExampleAs(TokensTest.READER);

            ShelfResponse response =
                    signedInAs(TokensTest.READER2, "GET", "/shelf/orders/2", "",
                            "X-Academy-Bug: lesson-08-hidden-bug-11");

            assertAnswer(response, 404, JSON, OneOrder.MISSING.replace("id 1", "id 2"));
        }

        @Test
        void h12AnswersAListWithoutATokenWithAnEmptyList() {
            placeTheSpecsExampleAs(TokensTest.READER);

            ShelfResponse response = send("GET", "/shelf/orders", "", HOST,
                    "X-Academy-Bug: lesson-08-hidden-bug-12");

            assertAnswer(response, 200, JSON, "[]");
        }

        @Test
        void h12StillListsTheOrdersOfTheirOwner() {
            placeTheSpecsExampleAs(TokensTest.READER);

            ShelfResponse response =
                    signedInAs(TokensTest.READER, "GET", "/shelf/orders", "",
                            "X-Academy-Bug: lesson-08-hidden-bug-12");

            assertAnswer(response, 200, JSON, "[" + Ordering.PLACED + "]");
        }

        @Test
        void h12StillListsNoOrdersOfAnotherReader() {
            placeTheSpecsExampleAs(TokensTest.READER);

            ShelfResponse response =
                    signedInAs(TokensTest.READER2, "GET", "/shelf/orders", "",
                            "X-Academy-Bug: lesson-08-hidden-bug-12");

            assertAnswer(response, 200, JSON, "[]");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Authorization: token-1", "Authorization: Bearer not-issued"})
        void h12StillRefusesAListWithATokenThatNamesNoUser(String authorization) {
            assertAnswer(send("GET", "/shelf/orders", "", HOST, authorization,
                    "X-Academy-Bug: lesson-08-hidden-bug-12"), 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @Test
        void h13ListsEveryOrderToAnySignedInCaller() {
            placeTheSpecsExampleAs(TokensTest.READER);
            placeTheSpecsExampleAs(TokensTest.READER2);
            String second = Ordering.PLACED.replace("{\"id\":1,\"owner\":\"reader\"",
                    "{\"id\":2,\"owner\":\"reader2\"");
            String bugHeader ="X-Academy-Bug: lesson-08-hidden-bug-13";

            assertAnswer(signedInAs(TokensTest.READER2, "GET", "/shelf/orders", "", bugHeader), 200, JSON,
                    "[" + Ordering.PLACED + "," + second + "]");
        }

        @Test
        void h13StillAsksForAToken() {
            assertAnswer(send("GET", "/shelf/orders", "", HOST, "X-Academy-Bug: lesson-08-hidden-bug-13"), 401,
                    JSON, TokenCheck.UNAUTHENTICATED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5", "lesson-08-hidden-bug-6", "lesson-08-hidden-bug-7", "lesson-08-hidden-bug-8",
                "lesson-08-hidden-bug-9", "lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11",
                "lesson-08-hidden-bug-12", "lesson-08-hidden-bug-13", "lesson-08-hidden-bug-14"})
        void theFinalProjectBugsLeaveBookOneAlone(String bug) {
            ShelfResponse correct = get("/shelf/books/1");

            ShelfResponse response = get("/shelf/books/1", "X-Academy-Bug: " + bug);

            assertAnswer(response, correct.status(), JSON, correct.bodyText());
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5", "lesson-08-hidden-bug-6", "lesson-08-hidden-bug-7", "lesson-08-hidden-bug-8",
                "lesson-08-hidden-bug-9", "lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11",
                "lesson-08-hidden-bug-12", "lesson-08-hidden-bug-13", "lesson-08-hidden-bug-14"})
        void theFinalProjectBugsLeaveTheBookListAlone(String bug) {
            ShelfResponse correct = get("/shelf/books");

            ShelfResponse response = get("/shelf/books", "X-Academy-Bug: " + bug);

            assertAnswer(response, correct.status(), JSON, correct.bodyText());
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5", "lesson-08-hidden-bug-6", "lesson-08-hidden-bug-7", "lesson-08-hidden-bug-8",
                "lesson-08-hidden-bug-9", "lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11",
                "lesson-08-hidden-bug-12", "lesson-08-hidden-bug-13", "lesson-08-hidden-bug-14"})
        void theFinalProjectBugsLeaveAMissingBookAlone(String bug) {
            ShelfResponse correct = get("/shelf/books/999");

            ShelfResponse response = get("/shelf/books/999", "X-Academy-Bug: " + bug);

            assertAnswer(response, correct.status(), JSON, correct.bodyText());
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5", "lesson-08-hidden-bug-6", "lesson-08-hidden-bug-7", "lesson-08-hidden-bug-8",
                "lesson-08-hidden-bug-9", "lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11",
                "lesson-08-hidden-bug-12", "lesson-08-hidden-bug-13", "lesson-08-hidden-bug-14"})
        void theFinalProjectBugsLetAnAdminCreateABook(String bug) {
            ShelfResponse response = asAdmin("POST", "/shelf/books", VALID, "X-Academy-Bug: " + bug);

            assertAnswer(response, 201, JSON, stored(26));
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5", "lesson-08-hidden-bug-6", "lesson-08-hidden-bug-7", "lesson-08-hidden-bug-8",
                "lesson-08-hidden-bug-9", "lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11",
                "lesson-08-hidden-bug-12", "lesson-08-hidden-bug-13", "lesson-08-hidden-bug-14"})
        void theFinalProjectBugsStillAskForATokenToCreateABook(String bug) {
            ShelfResponse response = send("POST", "/shelf/books", VALID, HOST, "X-Academy-Bug: " + bug);

            assertAnswer(response, 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5"})
        void thePricingBugsStillPlaceAnOrder(String bug) {
            ShelfResponse response = orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            assertThat(response.status()).as("status of an order of 5 copies of book 7 under %s", bug)
                    .isEqualTo(201);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5"})
        void thePricingBugsStillRefuseAnOrderBeyondTheStock(String bug) {
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = orderUnder(bug, REFUSED_WITH_A_LINE_THAT_FITS);

            assertAnswer(response, 409, JSON, Ordering.outOfStock(5));
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5"})
        void thePricingBugsLowerNoBookThatFitsWhenAnOrderIsRefused(String bug) {
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            orderUnder(bug, REFUSED_WITH_A_LINE_THAT_FITS);

            assertThat(stockOf(7)).as("stock of book 7 after a placed and a refused order under %s", bug)
                    .isEqualTo(35);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5"})
        void thePricingBugsLowerNoBookThatDoesNotFitWhenAnOrderIsRefused(String bug) {
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            orderUnder(bug, REFUSED_WITH_A_LINE_THAT_FITS);

            assertThat(stockOf(5)).as("stock of book 5 after a placed and a refused order under %s", bug)
                    .isEqualTo(1);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5"})
        void thePricingBugsStillHideAnOrderFromAnotherReader(String bug) {
            String bugHeader ="X-Academy-Bug: " + bug;
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = signedInAs(TokensTest.READER2, "GET", "/shelf/orders/1", "", bugHeader);

            assertAnswer(response, 404, JSON, OneOrder.MISSING);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5"})
        void thePricingBugsStillListNoOrdersOfAnotherReader(String bug) {
            String bugHeader ="X-Academy-Bug: " + bug;
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = signedInAs(TokensTest.READER2, "GET", "/shelf/orders", "", bugHeader);

            assertAnswer(response, 200, JSON, "[]");
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-2", "lesson-08-hidden-bug-3", "lesson-08-hidden-bug-4",
                "lesson-08-hidden-bug-5"})
        void thePricingBugsStillAskForATokenToListOrders(String bug) {
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = send("GET", "/shelf/orders", "", HOST, "X-Academy-Bug: " + bug);

            assertAnswer(response, 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-6", "lesson-08-hidden-bug-7", "lesson-08-hidden-bug-8",
                "lesson-08-hidden-bug-9", "lesson-08-hidden-bug-14"})
        void theStockBugsLeaveThePricingAlone(String bug) {
            ShelfResponse response = orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            assertAnswer(response, 201, JSON, Ordering.PLACED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-6", "lesson-08-hidden-bug-7", "lesson-08-hidden-bug-8",
                "lesson-08-hidden-bug-9", "lesson-08-hidden-bug-14"})
        void theStockBugsLetTheOwnerReadTheOrder(String bug) {
            String bugHeader ="X-Academy-Bug: " + bug;
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = signedInAs(TokensTest.READER, "GET", "/shelf/orders/1", "", bugHeader);

            assertAnswer(response, 200, JSON, Ordering.PLACED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-6", "lesson-08-hidden-bug-7", "lesson-08-hidden-bug-8",
                "lesson-08-hidden-bug-9", "lesson-08-hidden-bug-14"})
        void theStockBugsStillHideAnOrderFromAnotherReader(String bug) {
            String bugHeader ="X-Academy-Bug: " + bug;
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = signedInAs(TokensTest.READER2, "GET", "/shelf/orders/1", "", bugHeader);

            assertAnswer(response, 404, JSON, OneOrder.MISSING);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-6", "lesson-08-hidden-bug-7", "lesson-08-hidden-bug-8",
                "lesson-08-hidden-bug-9", "lesson-08-hidden-bug-14"})
        void theStockBugsStillListNoOrdersOfAnotherReader(String bug) {
            String bugHeader ="X-Academy-Bug: " + bug;
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = signedInAs(TokensTest.READER2, "GET", "/shelf/orders", "", bugHeader);

            assertAnswer(response, 200, JSON, "[]");
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-6", "lesson-08-hidden-bug-7", "lesson-08-hidden-bug-8",
                "lesson-08-hidden-bug-9", "lesson-08-hidden-bug-14"})
        void theStockBugsStillAskForATokenToListOrders(String bug) {
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = send("GET", "/shelf/orders", "", HOST, "X-Academy-Bug: " + bug);

            assertAnswer(response, 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11", "lesson-08-hidden-bug-12",
                "lesson-08-hidden-bug-13"})
        void theAccessBugsLeaveThePricingAlone(String bug) {
            ShelfResponse response = orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            assertAnswer(response, 201, JSON, Ordering.PLACED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11", "lesson-08-hidden-bug-12",
                "lesson-08-hidden-bug-13"})
        void theAccessBugsStillRefuseAnOrderBeyondTheStock(String bug) {
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = orderUnder(bug, REFUSED_WITH_A_LINE_THAT_FITS);

            assertAnswer(response, 409, JSON, Ordering.outOfStock(5));
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11", "lesson-08-hidden-bug-12",
                "lesson-08-hidden-bug-13"})
        void theAccessBugsLowerNoBookThatFitsWhenAnOrderIsRefused(String bug) {
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            orderUnder(bug, REFUSED_WITH_A_LINE_THAT_FITS);

            assertThat(stockOf(7)).as("stock of book 7 after a placed and a refused order under %s", bug)
                    .isEqualTo(35);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11", "lesson-08-hidden-bug-12",
                "lesson-08-hidden-bug-13"})
        void theAccessBugsLowerNoBookThatDoesNotFitWhenAnOrderIsRefused(String bug) {
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            orderUnder(bug, REFUSED_WITH_A_LINE_THAT_FITS);

            assertThat(stockOf(5)).as("stock of book 5 after a placed and a refused order under %s", bug)
                    .isEqualTo(1);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11", "lesson-08-hidden-bug-12",
                "lesson-08-hidden-bug-13"})
        void theAccessBugsLetTheOwnerReadTheOrder(String bug) {
            String bugHeader ="X-Academy-Bug: " + bug;
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = signedInAs(TokensTest.READER, "GET", "/shelf/orders/1", "", bugHeader);

            assertAnswer(response, 200, JSON, Ordering.PLACED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11", "lesson-08-hidden-bug-12",
                "lesson-08-hidden-bug-13"})
        void theAccessBugsLetAnAdminReadAnyOrder(String bug) {
            String bugHeader ="X-Academy-Bug: " + bug;
            orderUnder(bug, Ordering.SEVEN_TIMES_FIVE);

            ShelfResponse response = signedInAs(TokensTest.ADMIN, "GET", "/shelf/orders/1", "", bugHeader);

            assertAnswer(response, 200, JSON, Ordering.PLACED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11"})
        void theOneOrderBugsStillListNoOrdersOfAnotherReader(String bug) {
            placeTheSpecsExampleAs(TokensTest.READER);

            ShelfResponse response =
                    signedInAs(TokensTest.READER2, "GET", "/shelf/orders", "", "X-Academy-Bug: " + bug);

            assertAnswer(response, 200, JSON, "[]");
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-10", "lesson-08-hidden-bug-11"})
        void theOneOrderBugsStillAskForATokenToListOrders(String bug) {
            placeTheSpecsExampleAs(TokensTest.READER);

            ShelfResponse response = send("GET", "/shelf/orders", "", HOST, "X-Academy-Bug: " + bug);

            assertAnswer(response, 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-12", "lesson-08-hidden-bug-13"})
        void theListBugsStillHideAnOrderFromAnotherReader(String bug) {
            placeTheSpecsExampleAs(TokensTest.READER);

            ShelfResponse response =
                    signedInAs(TokensTest.READER2, "GET", "/shelf/orders/1", "", "X-Academy-Bug: " + bug);

            assertAnswer(response, 404, JSON, OneOrder.MISSING);
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-08-hidden-bug-12", "lesson-08-hidden-bug-13"})
        void theListBugsStillAskForATokenToReadAnOrder(String bug) {
            placeTheSpecsExampleAs(TokensTest.READER);

            ShelfResponse response = send("GET", "/shelf/orders/1", "", HOST, "X-Academy-Bug: " + bug);

            assertAnswer(response, 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        private ShelfResponse orderUnder(String bug, String body) {
            return signedInAs(TokensTest.READER, "POST", "/shelf/orders", body, "X-Academy-Bug: " + bug);
        }

        private void placeTheSpecsExampleAs(User user) {
            assertThat(signedInAs(user, "POST", "/shelf/orders", Ordering.SEVEN_TIMES_FIVE).status())
                    .as("status of the order placed by %s", user.username()).isEqualTo(201);
        }

        private ShelfResponse bookWriteBy(String caller, String method, String bug) {
            String bugHeader ="X-Academy-Bug: " + bug;
            String path = method.equals("POST") ? "/shelf/books" : "/shelf/books/2";
            String body = method.equals("POST") ? VALID : "";
            return switch (caller) {
                case "nobody" -> send(method, path, body, HOST, bugHeader);
                case "reader" -> signedInAs(user("reader"), method, path, body, bugHeader);
                case "unknown" -> send(method, path, body, HOST, "Authorization: Bearer not-issued", bugHeader);
                case "unschemed" -> send(method, path, body, HOST, "Authorization: " + tokens.issue(user("reader")),
                        bugHeader);
                default -> throw new IllegalArgumentException("No caller named " + caller);
            };
        }
    }

    @Nested
    class Identity {

        @ParameterizedTest
        @CsvSource({"GET, /shelf/books/1, ''", "GET, /shelf/books, ''",
                "GET, /shelf/books/999, X-Academy-Bug: lesson-01-missing-204",
                "GET, /shelf/books/1, X-Academy-Bug: nope", "GET, /shelf/nothing, ''", "POST, /shelf/reset, ''",
                "POST, /shelf/books/1, ''", "HEAD, /shelf/books/1, ''"})
        void everyAnswerTellsTheClientItIsKalinka(String method, String path, String header) {
            ShelfResponse response = header.isEmpty() ? send(method, path, "") : send(method, path, "", header);

            assertThat(response.headers()).as("headers of %s %s", method, path).contains(IDENTITY);
        }
    }

    @Nested
    class UnknownBugs {

        static String refusal(String shown) {
            return "{\"error\":\"UNKNOWN_BUG\",\"message\":\"No planted bug has the id \\\"" + shown
                    + "\\\". Send no X-Academy-Bug header for the bug-free Shelf.\"}";
        }

        @Test
        void anUnknownIdIsRefusedNeverAnsweredAsTheCorrectBuild() {
            assertAnswer(get("/shelf/books/1", "X-Academy-Bug: nope"), 400, "application/json;charset=UTF-8",
                    refusal("nope"));
        }

        @Test
        void anUnknownIdIsRefusedOnAPathNoEndpointHas() {
            ShelfResponse response = get("/shelf/nothing", "X-Academy-Bug: nope");

            assertThat(response.status()).as("status of GET /shelf/nothing with an unknown bug").isEqualTo(400);
        }

        @Test
        void anUnknownIdIsRefusedOnAnOptionsRequest() {
            ShelfResponse response = send("OPTIONS", "/shelf/books/1", "", "X-Academy-Bug: nope");

            assertThat(response.status()).as("status of OPTIONS /shelf/books/1 with an unknown bug").isEqualTo(400);
        }

        @Test
        void aLongIdIsEchoedCutToEightyCharacters() {
            String id = "x".repeat(81);

            assertThat(get("/shelf/books/1", "X-Academy-Bug: " + id).bodyText())
                    .as("refusal for an id of 81 characters").isEqualTo(refusal("x".repeat(80) + "..."));
        }

        @Test
        void anIdOfEightyCharactersIsEchoedWhole() {
            String id = "y".repeat(80);

            assertThat(get("/shelf/books/1", "X-Academy-Bug: " + id).bodyText())
                    .as("refusal for an id of 80 characters").isEqualTo(refusal(id));
        }

        @Test
        void theFirstBugHeaderCountsWhenItNamesAKnownId() {
            ShelfResponse response =
                    get("/shelf/books/999", "X-Academy-Bug: lesson-01-missing-500", "X-Academy-Bug: nope");

            assertThat(response.status()).as("status when the known id is sent first").isEqualTo(500);
        }

        @Test
        void theFirstBugHeaderCountsWhenItNamesAnUnknownId() {
            ShelfResponse response =
                    get("/shelf/books/999", "X-Academy-Bug: nope", "X-Academy-Bug: lesson-01-missing-500");

            assertThat(response.status()).as("status when the unknown id is sent first").isEqualTo(400);
        }
    }

    @Nested
    class Routing {

        @ParameterizedTest
        @ValueSource(strings = {"/shelf/nothing", "/shelf", "/shelf/", "/shelf/books/", "/shelf/books/1/",
                "/shelf//books/1", "/shelf/./books/1", "/shelf/x/../books/1", "/shelf/Books/1", "/api/../shelf/books/1"})
        void aPathNoEndpointHasIsNotFound(String path) {
            assertAnswer(get(path), 404, JSON, routingError(404, "Not Found", path));
        }

        @Test
        void theNotFoundBodyNamesThePathAsSent() {
            assertThat(get("/shelf/n%C3%A9;x=y").bodyText()).as("body of the not found answer for an encoded path")
                    .isEqualTo(routingError(404, "Not Found", "/shelf/n%C3%A9;x=y"));
        }

        @Test
        void aWrongMethodIsNotAllowed() {
            assertAnswer(send("POST", "/shelf/books/1", ""), 405, JSON,
                    routingError(405, "Method Not Allowed", "/shelf/books/1"));
        }

        @Test
        void aNotAllowedAnswerSendsAllowFirst() {
            ShelfResponse response = send("POST", "/shelf/books/1", "");

            assertThat(response.headers().sequencedKeySet()).as("header names of the not allowed answer, in order")
                    .containsExactly("Allow", "Content-Type", IDENTITY.getKey());
        }

        @Test
        void aPostEndpointNamesPostAndOptionsAsTheRightMethods() {
            assertThat(get("/shelf/reset").header("Allow")).as("Allow of GET /shelf/reset").contains("POST,OPTIONS");
        }

        @ParameterizedTest
        @CsvSource({"PUT, /shelf/books, 'GET,HEAD,POST,OPTIONS'",
                "POST, /shelf/books/1, 'GET,HEAD,PUT,PATCH,DELETE,OPTIONS'", "GET, /shelf/reset, 'POST,OPTIONS'",
                "GET, /shelf/auth/token, 'POST,OPTIONS'", "DELETE, /shelf/bugs, 'GET,HEAD,OPTIONS'",
                "PUT, /shelf/orders, 'GET,HEAD,POST,OPTIONS'", "POST, /shelf/orders/1, 'GET,HEAD,OPTIONS'"})
        void aNotAllowedAnswerListsEveryMethodOfThePath(String method, String path, String allow) {
            ShelfResponse response = send(method, path, "");

            assertThat(response.status()).as("status of %s %s", method, path).isEqualTo(405);
            assertThat(response.header("Allow")).as("Allow of %s %s", method, path).contains(allow);
        }

        @ParameterizedTest
        @CsvSource({"/shelf/books, 'GET,HEAD,POST,OPTIONS'", "/shelf/books/1, 'GET,HEAD,PUT,PATCH,DELETE,OPTIONS'",
                "/shelf/reset, 'POST,OPTIONS'", "/shelf/auth/token, 'POST,OPTIONS'", "/shelf/bugs, 'GET,HEAD,OPTIONS'",
                "/shelf/orders, 'GET,HEAD,POST,OPTIONS'", "/shelf/orders/1, 'GET,HEAD,OPTIONS'"})
        void optionsListsTheSameMethodsAsANotAllowedAnswer(String path, String allow) {
            assertThat(send("OPTIONS", path, "").header("Allow")).as("Allow of OPTIONS %s", path).contains(allow);
        }

        @Test
        void optionsListsTheMethodsOfAnEndpoint() {
            ShelfResponse response = send("OPTIONS", "/shelf/books/1", "");

            assertThat(response.status()).as("status of OPTIONS for a book").isEqualTo(200);
            assertThat(response.headers()).as("headers of OPTIONS for a book").containsExactly(
                    Map.entry("Allow", "GET,HEAD,PUT,PATCH,DELETE,OPTIONS"), Map.entry("Accept-Patch", ""), IDENTITY);
            assertThat(response.body()).as("body of OPTIONS for a book").isEmpty();
        }

        @Test
        void optionsListsTheMethodsForAClientThatAcceptsNoJson() {
            ShelfResponse response = send("OPTIONS", "/shelf/reset", "", "Accept: application/xml");

            assertThat(response.headers()).as("headers of OPTIONS for reset with Accept: application/xml")
                    .containsExactly(Map.entry("Allow", "POST,OPTIONS"), Map.entry("Accept-Patch", ""), IDENTITY);
        }

        @Test
        void optionsOnAPathNoEndpointHasIsNotFound() {
            assertThat(send("OPTIONS", "/shelf/nothing", "").status()).as("status of OPTIONS /shelf/nothing")
                    .isEqualTo(404);
        }

        @Test
        void aCorsPreflightIsAnsweredBeforeAnyRouting() {
            ShelfResponse response = send("OPTIONS", "/shelf/nothing", "", "Origin: http://127.0.0.1:8080",
                    "Access-Control-Request-Method: POST");

            assertThat(response.status()).as("status of the preflight").isEqualTo(200);
            assertThat(response.headers()).as("headers of the preflight")
                    .containsExactly(Map.entry("Allow", "GET, HEAD, POST, PUT, DELETE, OPTIONS, PATCH"), IDENTITY);
        }

        @Test
        void optionsWithAnOriginAloneIsNoPreflight() {
            ShelfResponse response = send("OPTIONS", "/shelf/nothing", "", "Origin: http://127.0.0.1:8080");

            assertThat(response.status()).as("status of OPTIONS with an Origin only").isEqualTo(404);
        }

        @Test
        void optionsWithARequestedMethodAloneIsNoPreflight() {
            ShelfResponse response = send("OPTIONS", "/shelf/nothing", "", "Access-Control-Request-Method: POST");

            assertThat(response.status()).as("status of OPTIONS with a requested method only").isEqualTo(404);
        }

        @Test
        void getWithBothCorsHeadersIsNoPreflight() {
            ShelfResponse response = send("GET", "/shelf/nothing", "", "Origin: http://127.0.0.1:8080",
                    "Access-Control-Request-Method: POST");

            assertThat(response.status()).as("status of GET with both CORS headers").isEqualTo(404);
        }

        @Test
        void aClientThatAcceptsNoJsonIsNotAcceptable() {
            ShelfResponse response = get("/shelf/books/1", "Accept: application/xml");

            assertThat(response.status()).as("status for Accept: application/xml").isEqualTo(406);
            assertThat(response.headers()).as("headers for Accept: application/xml")
                    .containsExactly(Map.entry("Accept", JSON), IDENTITY);
            assertThat(response.body()).as("body for Accept: application/xml").isEmpty();
        }

        @Test
        void aWrongMethodIsReportedBeforeAnUnacceptableType() {
            assertThat(send("POST", "/shelf/books/1", "", "Accept: application/xml").status())
                    .as("status of POST /shelf/books/1 with Accept: application/xml").isEqualTo(405);
        }

        @Test
        void aRoutingErrorHasNoBodyForAClientThatAcceptsNoJson() {
            assertStatusAlone(get("/shelf/nothing", "Accept: text/plain"), 404);
        }

        @Test
        void aRoutingErrorTakesTheJsonTypeTheClientNamed() {
            ShelfResponse response = get("/shelf/books/1", "Accept: application/problem+json");

            assertAnswer(response, 406, "application/problem+json",
                    routingError(406, "Not Acceptable", "/shelf/books/1"));
            assertThat(response.headers().sequencedKeySet()).as("header names of the not acceptable answer, in order")
                    .containsExactly("Accept", "Content-Type", IDENTITY.getKey());
        }

        @Test
        void aClientThatAsksForHtmlGetsTheRoutingErrorAsJson() {
            assertAnswer(get("/shelf/nothing", "Accept: text/html"), 404, JSON,
                    routingError(404, "Not Found", "/shelf/nothing"));
        }

        @Test
        void headAnswersLikeGetWithoutTheBody() {
            ShelfResponse response = send("HEAD", "/shelf/books/1", "");

            assertThat(response.status()).as("status of HEAD /shelf/books/1").isEqualTo(200);
            assertThat(response.header("Content-Type")).as("Content-Type of HEAD /shelf/books/1").contains(JSON);
            assertThat(response.body()).as("body of HEAD /shelf/books/1").isEmpty();
        }

        @Test
        void headDropsTheBodyOfANotFoundAnswer() {
            ShelfResponse response = send("HEAD", "/shelf/nothing", "");

            assertThat(response.body()).as("body of HEAD on a missing path").isEmpty();
        }

        @Test
        void headDropsTheBodyOfAnUnknownBugRefusal() {
            ShelfResponse response = send("HEAD", "/shelf/books/1", "", "X-Academy-Bug: nope");

            assertThat(response.body()).as("body of HEAD with an unknown bug").isEmpty();
        }

        @Test
        void headOnAPostEndpointIsNotAllowed() {
            assertThat(send("HEAD", "/shelf/reset", "").status()).as("status of HEAD /shelf/reset").isEqualTo(405);
        }
    }

    @Nested
    class TokenCheck {

        static final String UNAUTHENTICATED =
                "{\"error\":\"UNAUTHENTICATED\",\"message\":\"Send a valid token as Authorization: Bearer <token>.\"}";
        static final String FORBIDDEN = "{\"error\":\"FORBIDDEN\",\"message\":\"Only an ADMIN may change books.\"}";

        @ParameterizedTest
        @CsvSource({"POST, /shelf/books", "PUT, /shelf/books/1", "PATCH, /shelf/books/1", "DELETE, /shelf/books/1"})
        void aWriteWithoutAnAuthorizationHeaderIsUnauthenticated(String method, String path) {
            assertAnswer(send(method, path, VALID, HOST), 401, JSON, UNAUTHENTICATED);
        }

        @Test
        void aTokenWithoutTheBearerSchemeIsUnauthenticated() {
            ShelfResponse response =
                    send("POST", "/shelf/books", VALID, HOST, "Authorization: " + tokens.issue(TokensTest.ADMIN));

            assertAnswer(response, 401, JSON, UNAUTHENTICATED);
        }

        @Test
        void theBearerSchemeIsMatchedWithItsCase() {
            ShelfResponse response =
                    send("POST", "/shelf/books", VALID, HOST, "Authorization: bearer " + tokens.issue(TokensTest.ADMIN));

            assertAnswer(response, 401, JSON, UNAUTHENTICATED);
        }

        @Test
        void aTokenTheShelfDidNotIssueIsUnauthenticated() {
            assertAnswer(send("POST", "/shelf/books", VALID, HOST, "Authorization: Bearer not-issued"), 401, JSON,
                    UNAUTHENTICATED);
        }

        @Test
        void anExpiredTokenIsUnauthenticated() {
            MovableClock clock = new MovableClock();
            Tokens expiring = new Tokens(clock);
            ShelfApi api = new ShelfApi(new Shelf(), expiring, CLOCK);
            String token = expiring.issue(TokensTest.ADMIN);
            clock.now = clock.now.plus(Tokens.EXPIRES_IN);

            ShelfResponse response = api.answer(new ShelfRequest("POST", "/shelf/books", "",
                    Map.of("Host", List.of("localhost:8080"), "Authorization", List.of("Bearer " + token)),
                    VALID.getBytes(StandardCharsets.UTF_8)));

            assertAnswer(response, 401, JSON, UNAUTHENTICATED);
        }

        @Test
        void aReaderTokenIsForbidden() {
            ShelfResponse response =
                    send("POST", "/shelf/books", VALID, HOST, "Authorization: Bearer " + tokens.issue(TokensTest.READER));

            assertAnswer(response, 403, JSON, FORBIDDEN);
        }

        @Test
        void aRefusedWriteStoresNothing() {
            send("POST", "/shelf/books", VALID, HOST, "Authorization: Bearer " + tokens.issue(TokensTest.READER));

            assertThat(asAdmin("POST", "/shelf/books", VALID).header("Location"))
                    .as("Location of the next book after a refused write")
                    .contains("http://localhost:8080/shelf/books/26");
        }

        @ParameterizedTest
        @CsvSource({"GET, /shelf/books/1, 200", "HEAD, /shelf/books/1, 200", "GET, /shelf/books, 200",
                "OPTIONS, /shelf/books, 200", "POST, /shelf/reset, 204"})
        void readsOfBooksAndTheResetDoNotCheckTheToken(String method, String path, int status) {
            assertThat(send(method, path, "", "Authorization: Bearer not-issued").status())
                    .as("%s %s with a token the Shelf did not issue", method, path).isEqualTo(status);
        }

        @Test
        void theMethodIsCheckedBeforeTheToken() {
            assertThat(send("PUT", "/shelf/books", VALID, HOST).status()).as("status of PUT /shelf/books without a token")
                    .isEqualTo(405);
        }

        @Test
        void theAcceptHeaderIsCheckedBeforeTheToken() {
            assertThat(send("POST", "/shelf/books", VALID, HOST, "Accept: application/xml").status())
                    .as("status of POST /shelf/books with Accept: application/xml and no token").isEqualTo(406);
        }

        @Test
        void theTokenIsCheckedBeforeTheId() {
            assertAnswer(send("PUT", "/shelf/books/abc", VALID, HOST), 401, JSON, UNAUTHENTICATED);
        }
    }

    @Nested
    class Ordering {

        static final String SEVEN_TIMES_FIVE = "{\"lines\":[{\"bookId\":7,\"quantity\":5}]}";
        static final String PLACED = "{\"id\":1,\"owner\":\"reader\",\"lines\":[{\"bookId\":7,\"quantity\":5,"
                + "\"unitPrice\":11.15,\"lineTotal\":55.75}],\"subtotal\":55.75,\"discount\":5.58,\"total\":50.17,"
                + "\"status\":\"PLACED\"}";

        static String lines(String... lines) {
            return "{\"lines\":[" + String.join(",", lines) + "]}";
        }

        static String line(String bookId, String quantity) {
            return "{\"bookId\":" + bookId + ",\"quantity\":" + quantity + "}";
        }

        static String fieldError(String field, String message) {
            return "{\"field\":\"" + field + "\",\"message\":\"" + message + "\"}";
        }

        static String invalid(String... fieldErrors) {
            return "{\"error\":\"VALIDATION_FAILED\",\"message\":\"The order has invalid fields.\",\"fields\":["
                    + String.join(",", fieldErrors) + "]}";
        }

        static String outOfStock(long bookId) {
            return "{\"error\":\"OUT_OF_STOCK\",\"message\":\"Not enough stock for book " + bookId + ".\"}";
        }

        ShelfResponse order(String body, String... headers) {
            return orderAs(TokensTest.READER, body, headers);
        }

        ShelfResponse orderAs(User user, String body, String... headers) {
            return signedInAs(user, "POST", "/shelf/orders", body, headers);
        }

        @Test
        void theSpecsExampleIsAnsweredAsTheSpecWritesIt() {
            assertAnswer(order(SEVEN_TIMES_FIVE), 201, JSON, PLACED);
        }

        @Test
        void aPlacedOrderIsLocatedOnTheHostItWasSentTo() {
            assertThat(order(SEVEN_TIMES_FIVE).header("Location")).as("Location of the first order")
                    .contains("http://localhost:8080/shelf/orders/1");
        }

        @Test
        void eachPlacedOrderGetsTheNextId() {
            order(SEVEN_TIMES_FIVE);

            ShelfResponse second = order(SEVEN_TIMES_FIVE);

            assertThat(second.header("Location")).as("Location").contains("http://localhost:8080/shelf/orders/2");
            assertThat(second.bodyText()).as("body").startsWith("{\"id\":2,");
        }

        @ParameterizedTest
        @ValueSource(strings = {"reader", "reader2", "admin"})
        void theOwnerIsTheSignedInCallerOfAnyRole(String username) {
            ShelfResponse response = orderAs(user(username), SEVEN_TIMES_FIVE);

            assertThat(response.status()).as("status").isEqualTo(201);
            assertThat(response.bodyText()).as("body").contains("\"owner\":\"" + username + "\"");
        }

        @Test
        void aSubtotalOfExactly50GetsTheDiscount() {
            assertThat(order(lines(line("18", "4"))).bodyText()).as("amounts of 4 copies of book 18")
                    .contains("\"subtotal\":50.00,\"discount\":5.00,\"total\":45.00");
        }

        @Test
        void aSubtotalBelow50GetsNoDiscount() {
            assertThat(order(lines(line("4", "5"))).bodyText()).as("amounts of 5 copies of book 4")
                    .contains("\"subtotal\":49.95,\"discount\":0.00,\"total\":49.95");
        }

        @Test
        void aHalfCentOfDiscountIsRoundedUp() {
            assertThat(order(lines(line("7", "7"))).bodyText()).as("amounts of 7 copies of book 7")
                    .contains("\"subtotal\":78.05,\"discount\":7.81,\"total\":70.24");
        }

        @Test
        void aLineTotalIsTheUnitPriceTimesTheQuantity() {
            assertThat(order(lines(line("7", "5"))).bodyText()).as("line of 5 copies of book 7")
                    .contains("{\"bookId\":7,\"quantity\":5,\"unitPrice\":11.15,\"lineTotal\":55.75}");
        }

        @Test
        void theSubtotalIsTheSumOfTheLineTotals() {
            assertThat(order(lines(line("7", "5"), line("4", "1"))).bodyText())
                    .as("subtotal of 5 copies of book 7 and 1 copy of book 4").contains("\"subtotal\":65.74");
        }

        @Test
        void aPlacedOrderAnswersWithTheWholeOrder() {
            assertAnswer(order(lines(line("7", "5"), line("4", "1"))), 201, JSON, "{\"id\":1,\"owner\":\"reader\","
                    + "\"lines\":[{\"bookId\":7,\"quantity\":5,\"unitPrice\":11.15,\"lineTotal\":55.75},"
                    + "{\"bookId\":4,\"quantity\":1,\"unitPrice\":9.99,\"lineTotal\":9.99}],"
                    + "\"subtotal\":65.74,\"discount\":6.57,\"total\":59.17,\"status\":\"PLACED\"}");
        }

        @Test
        void theUnitPriceIsTheBooksPriceWhenTheOrderIsPlaced() {
            asAdmin("PATCH", "/shelf/books/7", "{\"price\":20.00}");

            assertThat(order(lines(line("7", "1"))).bodyText()).as("line of 1 copy of book 7 after its new price")
                    .contains("\"unitPrice\":20.00,\"lineTotal\":20.00");
        }

        @Test
        void aPlacedOrderLowersTheStockOfTheBookOnItsFirstLine() {
            order(lines(line("7", "5"), line("4", "1")));

            assertThat(stockOf(7)).as("stock of book 7 after an order of 5 copies").isEqualTo(35);
        }

        @Test
        void aPlacedOrderLowersTheStockOfTheBookOnItsSecondLine() {
            order(lines(line("7", "5"), line("4", "1")));

            assertThat(stockOf(4)).as("stock of book 4 after an order of 1 copy").isEqualTo(99);
        }

        @Test
        void exactlyTheStockIsEnough() {
            assertThat(order(lines(line("5", "1"))).status()).as("status of an order of the whole stock of book 5")
                    .isEqualTo(201);
        }

        @Test
        void anOrderOfExactlyTheStockLowersItToZero() {
            order(lines(line("5", "1")));

            assertThat(stockOf(5)).as("stock of book 5 after an order of its whole stock").isZero();
        }

        @Test
        void anOrderBeyondTheStockOfOneBookIsOutOfStock() {
            assertAnswer(order(lines(line("7", "5"), line("5", "2"))), 409, JSON, outOfStock(5));
        }

        @Test
        void anOrderBeyondTheStockOfOneBookLeavesTheStockOfTheBookThatFits() {
            order(lines(line("7", "5"), line("5", "2")));

            assertThat(stockOf(7)).as("stock of book 7, which fits, after a refused order").isEqualTo(40);
        }

        @Test
        void anOrderBeyondTheStockOfOneBookLeavesTheStockOfThatBook() {
            order(lines(line("7", "5"), line("5", "2")));

            assertThat(stockOf(5)).as("stock of book 5, which does not fit, after a refused order").isEqualTo(1);
        }

        @Test
        void twoLinesOfOneBookAreCheckedByTheirSum() {
            assertAnswer(order(lines(line("5", "1"), line("5", "1"))), 409, JSON, outOfStock(5));
        }

        @Test
        void twoLinesOfOneBookAreBothKept() {
            String sameBook = "{\"bookId\":7,\"quantity\":20,\"unitPrice\":11.15,\"lineTotal\":223.00}";

            assertThat(order(lines(line("7", "20"), line("7", "20"))).bodyText()).as("lines of two lines of book 7")
                    .contains("\"lines\":[" + sameBook + "," + sameBook + "]");
        }

        @Test
        void twoLinesOfOneBookLowerItsStockByTheirSum() {
            order(lines(line("7", "20"), line("7", "20")));

            assertThat(stockOf(7)).as("stock of book 7").isZero();
        }

        @Test
        void theFirstBookInLineOrderThatDoesNotFitIsNamed() {
            assertAnswer(order(lines(line("7", "30"), line("5", "2"), line("7", "20"))), 409, JSON, outOfStock(7));
        }

        @ParameterizedTest
        @ValueSource(strings = {"101", "10001", "99999999999999999999", "1e400", "100e2147483647", "10001.0"})
        void aQuantityAboveTheStockIsOutOfStockHoweverLarge(String quantity) {
            assertAnswer(order(lines(line("4", quantity))), 409, JSON, outOfStock(4));
        }

        @Test
        void aBookWithTheMostStockCanBeOrderedWhole() {
            asAdmin("PATCH", "/shelf/books/4", "{\"stock\":10000}");

            assertThat(order(lines(line("4", "10000"))).status()).as("status of an order of 10000 copies of book 4")
                    .isEqualTo(201);
        }

        @Test
        void anOrderOfTheMostStockLowersItToZero() {
            asAdmin("PATCH", "/shelf/books/4", "{\"stock\":10000}");

            order(lines(line("4", "10000")));

            assertThat(stockOf(4)).as("stock of book 4 after an order of all 10000 copies").isZero();
        }

        @ParameterizedTest
        @ValueSource(strings = {"10001", "1e400"})
        void aQuantityAboveTheMostStockIsOutOfStockEvenForABookWithTheMost(String quantity) {
            asAdmin("PATCH", "/shelf/books/4", "{\"stock\":10000}");

            assertAnswer(order(lines(line("4", quantity))), 409, JSON, outOfStock(4));
        }

        @Test
        void aRefusedOrderUsesNoId() {
            order(lines(line("5", "2")));
            order(lines(line("999", "1")));
            send("POST", "/shelf/orders", SEVEN_TIMES_FIVE, HOST);

            assertThat(order(SEVEN_TIMES_FIVE).header("Location")).as("Location of the first order after three refused")
                    .contains("http://localhost:8080/shelf/orders/1");
        }

        @Test
        void aResetRestoresTheStock() {
            order(SEVEN_TIMES_FIVE);
            order(SEVEN_TIMES_FIVE);

            send("POST", "/shelf/reset", "");

            assertThat(stockOf(7)).as("stock of book 7").isEqualTo(40);
        }

        @Test
        void aResetStartsOrderIdsAt1Again() {
            order(SEVEN_TIMES_FIVE);
            order(SEVEN_TIMES_FIVE);

            send("POST", "/shelf/reset", "");

            assertThat(order(SEVEN_TIMES_FIVE).header("Location")).as("Location of the next order")
                    .contains("http://localhost:8080/shelf/orders/1");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   ", "[]", "42", "\"lines\"", "null", "{\"lines\":"})
        void aBodyThatIsNotAJsonObjectIsRefusedWithNoFields(String body) {
            assertAnswer(order(body), 400, JSON, NOT_AN_OBJECT);
        }

        @ParameterizedTest
        @ValueSource(strings = {"1e2147483648", "1e-2147483649"})
        void aBodyWithANumberTooLargeToReadIsRefusedWithNoFields(String number) {
            assertAnswer(order("{\"note\":" + number + "," + SEVEN_TIMES_FIVE.substring(1)), 400, JSON, NOT_AN_OBJECT);
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{\"lines\":null}", "{\"line\":[{\"bookId\":7,\"quantity\":5}]}"})
        void aBodyWithoutLinesNamesThemAsRequired(String body) {
            assertAnswer(order(body), 400, JSON, invalid(fieldError("lines", "is required")));
        }

        @ParameterizedTest
        @ValueSource(strings = {"{\"lines\":[]}", "{\"lines\":{}}", "{\"lines\":7}", "{\"lines\":\"7\"}",
                "{\"lines\":true}"})
        void linesThatAreNotAListOfOneOrMoreAreRefused(String body) {
            assertAnswer(order(body), 400, JSON, invalid(fieldError("lines", "must be a list of 1 or more lines")));
        }

        @ParameterizedTest
        @ValueSource(strings = {"999", "26", "0", "-7", "7.5", "\"7\"", "true", "[7]", "{}",
                "99999999999999999999", "-99999999999999999999", "1e400"})
        void aBookIdThatNamesNoBookIsRefused(String bookId) {
            assertAnswer(order(lines(line(bookId, "5"))), 400, JSON,
                    invalid(fieldError("lines[0].bookId", "must be the id of a book")));
        }

        @Test
        void aDeletedBookCannotBeOrdered() {
            asAdmin("DELETE", "/shelf/books/7", "");

            assertAnswer(order(SEVEN_TIMES_FIVE), 400, JSON,
                    invalid(fieldError("lines[0].bookId", "must be the id of a book")));
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "0.0", "-1", "1.5", "0.5", "10001.5", "\"5\"", "true", "[5]", "{}"})
        void aQuantityThatIsNotAWholeNumberOfOneOrMoreIsRefused(String quantity) {
            assertAnswer(order(lines(line("7", quantity))), 400, JSON,
                    invalid(fieldError("lines[0].quantity", "must be a whole number of 1 or more")));
        }

        @Test
        void wholeNumbersAreJudgedByTheirValue() {
            assertAnswer(order(lines(line("7.0", "5.00"))), 201, JSON, PLACED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{\"bookId\":null,\"quantity\":null}", "7", "\"line\"", "[7,5]", "null"})
        void aLineWithoutItsFieldsNamesBothAsRequired(String line) {
            assertAnswer(order(lines(line)), 400, JSON, invalid(fieldError("lines[0].bookId", "is required"),
                    fieldError("lines[0].quantity", "is required")));
        }

        @Test
        void eachInvalidFieldIsNamedOnceInLineOrderCountingFrom0() {
            assertAnswer(order(lines(line("999", "0"), line("7", "5"), line("\"x\"", "1"))), 400, JSON,
                    invalid(fieldError("lines[0].bookId", "must be the id of a book"),
                            fieldError("lines[0].quantity", "must be a whole number of 1 or more"),
                            fieldError("lines[2].bookId", "must be the id of a book")));
        }

        @Test
        void aRefusedBodyChangesNoStock() {
            order(lines(line("7", "5"), line("999", "1")));

            assertThat(stockOf(7)).as("stock of book 7").isEqualTo(40);
        }

        @Test
        void unknownFieldsAreIgnored() {
            assertAnswer(order("{\"lines\":[{\"bookId\":7,\"quantity\":5,\"gift\":true}],\"note\":\"x\"}"), 201,
                    JSON, PLACED);
        }

        @Test
        void theContentTypeIsNotChecked() {
            assertAnswer(order(SEVEN_TIMES_FIVE, "Content-Type: text/plain"), 201, JSON, PLACED);
        }

        @Test
        void anOrderIsPlacedUnderAPlantedBugAsOnTheCorrectBuild() {
            assertAnswer(order(SEVEN_TIMES_FIVE, "X-Academy-Bug: lesson-04-hidden-bug-1"), 201, JSON, PLACED);
        }

        @Test
        void anOrderWithoutAnAuthorizationHeaderIsUnauthenticated() {
            assertAnswer(send("POST", "/shelf/orders", SEVEN_TIMES_FIVE, HOST), 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @Test
        void aTokenWithoutTheBearerSchemeIsUnauthenticated() {
            ShelfResponse response = send("POST", "/shelf/orders", SEVEN_TIMES_FIVE, HOST,
                    "Authorization: " + tokens.issue(TokensTest.READER));

            assertAnswer(response, 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @Test
        void aTokenTheShelfDidNotIssueIsUnauthenticated() {
            assertAnswer(send("POST", "/shelf/orders", SEVEN_TIMES_FIVE, HOST, "Authorization: Bearer not-issued"), 401,
                    JSON, TokenCheck.UNAUTHENTICATED);
        }

        @Test
        void anExpiredTokenIsUnauthenticated() {
            MovableClock clock = new MovableClock();
            Tokens expiring = new Tokens(clock);
            ShelfApi api = new ShelfApi(new Shelf(), expiring, CLOCK);
            String token = expiring.issue(TokensTest.READER);
            clock.now = clock.now.plus(Tokens.EXPIRES_IN);

            ShelfResponse response = api.answer(new ShelfRequest("POST", "/shelf/orders", "",
                    Map.of("Host", List.of("localhost:8080"), "Authorization", List.of("Bearer " + token)),
                    SEVEN_TIMES_FIVE.getBytes(StandardCharsets.UTF_8)));

            assertAnswer(response, 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @Test
        void theTokenIsCheckedBeforeTheBody() {
            assertAnswer(send("POST", "/shelf/orders", "[]", HOST), 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @Test
        void theMethodIsCheckedBeforeTheToken() {
            assertThat(send("DELETE", "/shelf/orders", "", HOST).status()).as("status").isEqualTo(405);
        }

        @Test
        void theAcceptHeaderIsCheckedBeforeTheToken() {
            assertThat(send("POST", "/shelf/orders", SEVEN_TIMES_FIVE, HOST, "Accept: application/xml").status())
                    .as("status").isEqualTo(406);
        }

        @Test
        void anOrderThatCannotBeWrittenInTheAskedCharsetIsABareServerError() {
            assertStatusAlone(order(SEVEN_TIMES_FIVE, "Accept: application/json;charset=UTF-16"), 500);
        }

        @Test
        void anOrderThatCannotBeWrittenInTheAskedCharsetLowersNoStock() {
            order(SEVEN_TIMES_FIVE, "Accept: application/json;charset=UTF-16");

            assertThat(stockOf(7)).as("stock of book 7 after an order answered in UTF-16").isEqualTo(40);
        }

        @Test
        void anOrderThatCannotBeWrittenInTheAskedCharsetUsesNoId() {
            order(SEVEN_TIMES_FIVE, "Accept: application/json;charset=UTF-16");

            assertThat(order(SEVEN_TIMES_FIVE).header("Location")).as("Location of the order after one in UTF-16")
                    .contains("http://localhost:8080/shelf/orders/1");
        }
    }

    @Nested
    class ListingOrders {

        void place(User user) {
            assertThat(signedInAs(user, "POST", "/shelf/orders", Ordering.SEVEN_TIMES_FIVE).status())
                    .as("status of the order placed by %s", user.username()).isEqualTo(201);
        }

        List<Long> idsListedFor(User user) {
            ShelfResponse response = signedInAs(user, "GET", "/shelf/orders", "");
            assertThat(response.status()).as("status of GET /shelf/orders as %s", user.username()).isEqualTo(200);
            List<Long> ids = new ArrayList<>();
            JsonMapper.builder().build().readTree(response.bodyText())
                    .forEach(order -> ids.add(order.get("id").longValue()));
            return ids;
        }

        @Test
        void aCallerWithNoOrdersGetsAnEmptyList() {
            assertAnswer(signedInAs(TokensTest.READER, "GET", "/shelf/orders", ""), 200, JSON, "[]");
        }

        @Test
        void aPlacedOrderIsListedAsItWasAnswered() {
            place(TokensTest.READER);

            assertAnswer(signedInAs(TokensTest.READER, "GET", "/shelf/orders", ""), 200, JSON,
                    "[" + Ordering.PLACED + "]");
        }

        @Test
        void aCallerListsOnlyTheirOwnOrdersInIdOrder() {
            place(TokensTest.READER);
            place(TokensTest.READER2);
            place(TokensTest.READER);

            assertThat(idsListedFor(TokensTest.READER)).as("the reader's orders").containsExactly(1L, 3L);
        }

        @Test
        void aCallerWithOneOrderAmongOthersListsOnlyThatOrder() {
            place(TokensTest.READER);
            place(TokensTest.READER2);
            place(TokensTest.READER);

            assertThat(idsListedFor(TokensTest.READER2)).as("reader2's orders").containsExactly(2L);
        }

        @Test
        void anAdminListsOnlyTheAdminsOwnOrders() {
            place(TokensTest.READER);
            place(TokensTest.ADMIN);

            assertThat(idsListedFor(TokensTest.ADMIN)).as("the admin's orders").containsExactly(2L);
        }

        @Test
        void aResetEmptiesEveryList() {
            place(TokensTest.READER);

            send("POST", "/shelf/reset", "");

            assertThat(idsListedFor(TokensTest.READER)).as("the reader's orders after a reset").isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "Authorization: token-1", "Authorization: Bearer not-issued"})
        void aListWithoutAValidTokenIsUnauthenticated(String authorization) {
            String[] headers = authorization.isEmpty() ? new String[] {HOST} : new String[] {HOST, authorization};

            assertAnswer(send("GET", "/shelf/orders", "", headers), 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @Test
        void headAnswersTheListWithoutABody() {
            ShelfResponse response = signedInAs(TokensTest.READER, "HEAD", "/shelf/orders", "");

            assertThat(response.status()).as("status").isEqualTo(200);
            assertThat(response.body()).as("body").isEmpty();
        }
    }

    @Nested
    class OneOrder {

        static final String MISSING = "{\"error\":\"ORDER_NOT_FOUND\",\"message\":\"No order with id 1\"}";

        @BeforeEach
        void theReaderPlacesTheSpecsExample() {
            assertThat(signedInAs(TokensTest.READER, "POST", "/shelf/orders", Ordering.SEVEN_TIMES_FIVE).status())
                    .as("status of the reader's order").isEqualTo(201);
        }

        ShelfResponse orderOne(User user) {
            return signedInAs(user, "GET", "/shelf/orders/1", "");
        }

        @Test
        void theOwnerReadsTheOrderAsItWasAnswered() {
            assertAnswer(orderOne(TokensTest.READER), 200, JSON, Ordering.PLACED);
        }

        @Test
        void anAdminReadsAnyonesOrder() {
            assertAnswer(orderOne(TokensTest.ADMIN), 200, JSON, Ordering.PLACED);
        }

        @Test
        void readingTheSameOrderTwiceKeepsTheStock() {
            orderOne(TokensTest.READER);
            orderOne(TokensTest.READER);

            assertThat(stockOf(7)).as("stock of book 7 after an order of 5 copies, read twice by its owner")
                    .isEqualTo(35);
        }

        @Test
        void anotherReadersOrderIsNotFound() {
            assertAnswer(orderOne(TokensTest.READER2), 404, JSON, MISSING);
        }

        @Test
        void anotherReadersOrderLooksExactlyLikeAMissingOne() {
            send("POST", "/shelf/reset", "");
            ShelfResponse missing = orderOne(TokensTest.READER2);
            assertThat(signedInAs(TokensTest.READER, "POST", "/shelf/orders", Ordering.SEVEN_TIMES_FIVE).status())
                    .as("status of the reader's order placed again after the reset").isEqualTo(201);

            ShelfResponse someoneElses = orderOne(TokensTest.READER2);

            assertThat(someoneElses.headers()).as("headers of another reader's order").isEqualTo(missing.headers());
            assertThat(someoneElses.bodyText()).as("body of another reader's order").isEqualTo(missing.bodyText());
        }

        @ParameterizedTest
        @ValueSource(strings = {"2", "0", "-1", "99999999999999999999"})
        void aWholeNumberWithNoOrderIsNotFound(String id) {
            assertAnswer(signedInAs(TokensTest.READER, "GET", "/shelf/orders/" + id, ""), 404, JSON,
                    "{\"error\":\"ORDER_NOT_FOUND\",\"message\":\"No order with id " + id + "\"}");
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "1.0", "1e3", "+1", "one"})
        void anIdThatIsNotAWholeNumberIsInvalid(String id) {
            assertAnswer(signedInAs(TokensTest.READER, "GET", "/shelf/orders/" + id, ""), 400, JSON,
                    "{\"error\":\"INVALID_ID\",\"message\":\"The order id must be a whole number, was \\\"" + id
                            + "\\\"\"}");
        }

        @Test
        void theTokenIsCheckedBeforeTheId() {
            assertAnswer(send("GET", "/shelf/orders/abc", "", HOST), 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "Authorization: token-1", "Authorization: Bearer not-issued"})
        void anOrderWithoutAValidTokenIsUnauthenticated(String authorization) {
            String[] headers = authorization.isEmpty() ? new String[] {HOST} : new String[] {HOST, authorization};

            assertAnswer(send("GET", "/shelf/orders/1", "", headers), 401, JSON, TokenCheck.UNAUTHENTICATED);
        }

        @Test
        void anOrderKeepsItsLinesAndAmountsWhenItsBookChanges() {
            asAdmin("PATCH", "/shelf/books/7", "{\"price\":20.00}");
            asAdmin("DELETE", "/shelf/books/7", "");

            assertAnswer(orderOne(TokensTest.READER), 200, JSON, Ordering.PLACED);
        }

        @Test
        void aResetForgetsTheOrder() {
            send("POST", "/shelf/reset", "");

            assertAnswer(orderOne(TokensTest.READER), 404, JSON, MISSING);
        }

        @Test
        void headAnswersTheOrderWithoutABody() {
            ShelfResponse response = signedInAs(TokensTest.READER, "HEAD", "/shelf/orders/1", "");

            assertThat(response.status()).as("status").isEqualTo(200);
            assertThat(response.body()).as("body").isEmpty();
        }

        @Test
        void theAcceptHeaderIsCheckedBeforeTheToken() {
            assertThat(send("GET", "/shelf/orders/1", "", HOST, "Accept: application/xml").status()).as("status")
                    .isEqualTo(406);
        }
    }

    @Nested
    class Creating {

        @Test
        void aCreatedBookIsAnsweredWithItsStoredFields() {
            assertAnswer(asAdmin("POST", "/shelf/books", VALID), 201, JSON, stored(26));
        }

        @Test
        void aCreatedBookIsLocatedByAnAbsoluteUrl() {
            assertThat(asAdmin("POST", "/shelf/books", VALID).header("Location"))
                    .as("Location header of the first created book")
                    .contains("http://localhost:8080/shelf/books/26");
        }

        @Test
        void theLocationNamesTheHostTheRequestCameTo() {
            ShelfResponse response = send("POST", "/shelf/books", VALID, "Host: 127.0.0.1:51234", adminToken());

            assertThat(response.header("Location")).as("Location header for a request sent to host 127.0.0.1:51234")
                    .contains("http://127.0.0.1:51234/shelf/books/26");
        }

        @Test
        void aCreatedBookIsReadAtItsId() {
            asAdmin("POST", "/shelf/books", VALID);

            assertAnswer(get("/shelf/books/26"), 200, JSON, stored(26));
        }

        @Test
        void aCreatedBookJoinsTheList() {
            asAdmin("POST", "/shelf/books", VALID);

            assertThat(page("?page=3")).as("page 3 of the list after book 26 is created")
                    .isEqualTo(new Page(ids(21, 26), 3, 10, 26, 3));
        }

        @Test
        void eachCreatedBookGetsTheNextId() {
            asAdmin("POST", "/shelf/books", VALID);

            assertThat(asAdmin("POST", "/shelf/books", VALID).header("Location"))
                    .as("Location header of the second created book")
                    .contains("http://localhost:8080/shelf/books/27");
        }

        @Test
        void aRefusedCreateUsesNoId() {
            asAdmin("POST", "/shelf/books", "{}");

            assertThat(asAdmin("POST", "/shelf/books", VALID).header("Location"))
                    .as("Location header of the first created book after a refused create")
                    .contains("http://localhost:8080/shelf/books/26");
        }

        @Test
        void aResetMakesTheNextId26Again() {
            asAdmin("POST", "/shelf/books", VALID);

            send("POST", "/shelf/reset", "");

            assertThat(asAdmin("POST", "/shelf/books", VALID).header("Location"))
                    .as("Location header of the first book created after a reset")
                    .contains("http://localhost:8080/shelf/books/26");
        }

        @Test
        void anIdAndAnUnknownFieldInTheBodyAreIgnored() {
            String body = VALID.replace("{", "{\"id\":5,\"color\":\"red\",");

            assertAnswer(asAdmin("POST", "/shelf/books", body), 201, JSON, stored(26));
        }

        @Test
        void textIsStoredAsSentWithItsSpaces() {
            String body = VALID.replace("\"Oracles in Practice\"", "\"  Oracles in Practice  \"");

            assertThat(asAdmin("POST", "/shelf/books", body).bodyText())
                    .as("title of a book created with spaces around its title")
                    .contains("\"title\":\"  Oracles in Practice  \"");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", ",\"tags\":null"})
        void absentOrNullTagsAreStoredAsAnEmptyList(String tagsAsSent) {
            String body = VALID.replace(",\"tags\":[\"oracles\"]", tagsAsSent);

            assertThat(asAdmin("POST", "/shelf/books", body).bodyText())
                    .as("tags of a book created with tags sent as [%s]", tagsAsSent)
                    .endsWith("\"tags\":[]}");
        }

        @Test
        void aDuplicateIsbnIsAllowed() {
            String body = VALID.replace("9781111111112", "9780000000001");

            assertThat(asAdmin("POST", "/shelf/books", body).status()).as("status of a create with a duplicate ISBN")
                    .isEqualTo(201);
        }

        @ParameterizedTest
        @CsvSource({"12.990, 12.99", "15, 15.00", "0.1, 0.10"})
        void aPriceIsStoredWithTwoDecimals(String sent, String written) {
            String body = VALID.replace("12.99", sent);

            assertThat(asAdmin("POST", "/shelf/books", body).bodyText()).as("price of a book created with price %s", sent)
                    .contains("\"price\":" + written + ",");
        }

        @Test
        void aStockWithAWholeValueIsStoredAsAWholeNumber() {
            String body = VALID.replace("\"stock\":3", "\"stock\":2.0");

            assertThat(asAdmin("POST", "/shelf/books", body).bodyText()).contains("\"stock\":2,");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "not json", "[]", "null", "\"a book\"", "12"})
        void aBodyThatIsNotAJsonObjectHasNoFieldToName(String body) {
            assertAnswer(asAdmin("POST", "/shelf/books", body), 400, JSON, NOT_AN_OBJECT);
        }

        @Test
        void everyMissingFieldIsNamedInTheOrderOfTheRules() {
            assertAnswer(asAdmin("POST", "/shelf/books", "{}"), 400, JSON, "{\"error\":\"VALIDATION_FAILED\","
                    + "\"message\":\"The book has invalid fields.\",\"fields\":["
                    + "{\"field\":\"title\",\"message\":\"is required\"},"
                    + "{\"field\":\"author\",\"message\":\"is required\"},"
                    + "{\"field\":\"isbn\",\"message\":\"is required\"},"
                    + "{\"field\":\"price\",\"message\":\"is required\"},"
                    + "{\"field\":\"stock\",\"message\":\"is required\"}]}");
        }

        @Test
        void aFormPostWithoutAQueryIsReadAsAnEmptyBody() {
            ShelfResponse response = asAdmin("POST", "/shelf/books", VALID,
                    "Content-Type: application/x-www-form-urlencoded");

            assertAnswer(response, 400, JSON, NOT_AN_OBJECT);
        }

        @Test
        void aCreateThatCannotBeWrittenInTheAskedCharsetStoresNothing() {
            asAdmin("POST", "/shelf/books", VALID, "Accept: application/json;charset=UTF-16");

            assertThat(asAdmin("POST", "/shelf/books", VALID).header("Location"))
                    .contains("http://localhost:8080/shelf/books/26");
        }

        @Test
        void aCreateThatCannotBeWrittenInTheAskedCharsetIsABareServerError() {
            ShelfResponse response = asAdmin("POST", "/shelf/books", VALID, "Accept: application/json;charset=UTF-16");

            assertStatusAlone(response, 500);
        }
    }

    @Nested
    class Replacing {

        @Test
        void aReplacedBookIsAnsweredWithItsStoredFields() {
            assertAnswer(asAdmin("PUT", "/shelf/books/2", VALID), 200, JSON, stored(2));
        }

        @Test
        void aReplacedBookIsReadAtItsId() {
            asAdmin("PUT", "/shelf/books/2", VALID);

            assertAnswer(get("/shelf/books/2"), 200, JSON, stored(2));
        }

        @Test
        void theIdOfAReplacedBookIsThePathsId() {
            String body = VALID.replace("{", "{\"id\":99,");

            assertAnswer(asAdmin("PUT", "/shelf/books/2", body), 200, JSON, stored(2));
        }

        @Test
        void aReplacementWithoutTagsStoresNone() {
            String body = VALID.replace(",\"tags\":[\"oracles\"]", "");

            assertThat(asAdmin("PUT", "/shelf/books/1", body).bodyText()).endsWith("\"tags\":[]}");
        }

        @Test
        void aPutToAnIdWithNoBookIsNotFound() {
            assertAnswer(asAdmin("PUT", "/shelf/books/99", VALID), 404, JSON,
                    "{\"error\":\"BOOK_NOT_FOUND\",\"message\":\"No book with id 99\"}");
        }

        @Test
        void aPutNeverCreatesABook() {
            asAdmin("PUT", "/shelf/books/99", VALID);

            assertThat(get("/shelf/books/99").status()).isEqualTo(404);
        }

        @Test
        void aPutToANumberTooLargeForALongIsNotFound() {
            assertThat(asAdmin("PUT", "/shelf/books/99999999999999999999999", VALID).status()).isEqualTo(404);
        }

        @Test
        void aPutToAnIdThatIsNotAWholeNumberIsInvalid() {
            assertAnswer(asAdmin("PUT", "/shelf/books/abc", VALID), 400, JSON,
                    "{\"error\":\"INVALID_ID\",\"message\":\"The book id must be a whole number, was \\\"abc\\\"\"}");
        }

        @Test
        void theBookIsCheckedBeforeTheBody() {
            assertThat(asAdmin("PUT", "/shelf/books/99", "{}").status()).isEqualTo(404);
        }

        @Test
        void aRefusedReplacementChangesNothing() {
            asAdmin("PUT", "/shelf/books/1", "{}");

            assertAnswer(get("/shelf/books/1"), 200, JSON, BOOK_1);
        }

        @Test
        void aReplacementThatCannotBeWrittenInTheAskedCharsetChangesNothing() {
            asAdmin("PUT", "/shelf/books/1", VALID, "Accept: application/json;charset=UTF-16");

            assertAnswer(get("/shelf/books/1"), 200, JSON, BOOK_1);
        }

        @Test
        void theBugsOfReadingBookOneLeaveItsReplacementAlone() {
            ShelfResponse response = asAdmin("PUT", "/shelf/books/1", VALID,
                    "X-Academy-Bug: lesson-01-book-get-500");

            assertAnswer(response, 200, JSON, stored(1));
        }

        @Test
        void theBugsOfAMissingBookLeaveAPutToItAlone() {
            ShelfResponse response = asAdmin("PUT", "/shelf/books/99", VALID,
                    "X-Academy-Bug: lesson-01-missing-204");

            assertAnswer(response, 404, JSON, "{\"error\":\"BOOK_NOT_FOUND\",\"message\":\"No book with id 99\"}");
        }
    }

    @Nested
    class Updating {

        static final String BOOK_1_PRICED_AT_19_50 = BOOK_1.replace("24.50", "19.50");

        @Test
        void aPatchChangesOnlyTheFieldsItSends() {
            assertAnswer(asAdmin("PATCH", "/shelf/books/1", "{\"price\":19.50}"), 200, JSON, BOOK_1_PRICED_AT_19_50);
        }

        @Test
        void aPatchedBookIsReadAtItsId() {
            asAdmin("PATCH", "/shelf/books/1", "{\"price\":19.50}");

            assertAnswer(get("/shelf/books/1"), 200, JSON, BOOK_1_PRICED_AT_19_50);
        }

        @Test
        void zeroAndAnEmptyListAreApplied() {
            String patched = BOOK_1.replace("\"stock\":12", "\"stock\":0").replace("[\"testing\",\"craft\"]", "[]");

            assertAnswer(asAdmin("PATCH", "/shelf/books/1", "{\"stock\":0,\"tags\":[]}"), 200, JSON, patched);
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{\"color\":\"red\"}", "{\"id\":9}"})
        void aPatchWithNoFieldOfTheRulesChangesNothing(String body) {
            assertAnswer(asAdmin("PATCH", "/shelf/books/1", body), 200, JSON, BOOK_1);
        }

        @ParameterizedTest
        @ValueSource(strings = {"title", "author", "isbn", "price", "stock", "tags"})
        void aFieldSentAsNullIsRefusedByName(String field) {
            ShelfResponse response = asAdmin("PATCH", "/shelf/books/1", "{\"" + field + "\":null}");

            assertThat(response.status()).as("status").isEqualTo(400);
            assertThat(response.bodyText()).as("body").contains("\"fields\":[{\"field\":\"" + field + "\"");
        }

        @Test
        void aPatchedFieldMeetsItsRule() {
            assertAnswer(asAdmin("PATCH", "/shelf/books/1", "{\"title\":\"\"}"), 400, JSON,
                    "{\"error\":\"VALIDATION_FAILED\",\"message\":\"The book has invalid fields.\",\"fields\":["
                            + "{\"field\":\"title\",\"message\":\"must be 1 to 120 characters after trimming\"}]}");
        }

        @Test
        void aPatchBodyThatIsNotAJsonObjectHasNoFieldToName() {
            assertAnswer(asAdmin("PATCH", "/shelf/books/1", "[]"), 400, JSON, NOT_AN_OBJECT);
        }

        @Test
        void aRefusedPatchChangesNothing() {
            asAdmin("PATCH", "/shelf/books/1", "{\"price\":19.50,\"title\":\"\"}");

            assertAnswer(get("/shelf/books/1"), 200, JSON, BOOK_1);
        }

        @Test
        void aPatchToAnIdWithNoBookIsNotFound() {
            assertAnswer(asAdmin("PATCH", "/shelf/books/99", "{\"price\":19.50}"), 404, JSON,
                    "{\"error\":\"BOOK_NOT_FOUND\",\"message\":\"No book with id 99\"}");
        }

        @Test
        void aPatchToAnIdThatIsNotAWholeNumberIsInvalid() {
            assertThat(asAdmin("PATCH", "/shelf/books/abc", "{}").status()).isEqualTo(400);
        }

        @Test
        void theBookIsCheckedBeforeThePatch() {
            assertThat(asAdmin("PATCH", "/shelf/books/99", "{\"title\":\"\"}").status()).isEqualTo(404);
        }

        @Test
        void aPatchThatCannotBeWrittenInTheAskedCharsetChangesNothing() {
            asAdmin("PATCH", "/shelf/books/1", "{\"price\":19.50}", "Accept: application/json;charset=UTF-16");

            assertAnswer(get("/shelf/books/1"), 200, JSON, BOOK_1);
        }

        @Test
        void aPatchThatCannotBeWrittenInTheAskedCharsetIsABareServerError() {
            ShelfResponse response =
                    asAdmin("PATCH", "/shelf/books/1", "{\"price\":19.50}", "Accept: application/json;charset=UTF-16");

            assertStatusAlone(response, 500);
        }
    }

    @Nested
    class Deleting {

        @Test
        void aDeleteAnswersNoContent() {
            assertStatusAlone(asAdmin("DELETE", "/shelf/books/2", ""), 204);
        }

        @Test
        void aDeletedBookIsNotFound() {
            asAdmin("DELETE", "/shelf/books/2", "");

            assertAnswer(get("/shelf/books/2"), 404, JSON,
                    "{\"error\":\"BOOK_NOT_FOUND\",\"message\":\"No book with id 2\"}");
        }

        @Test
        void aDeletedBookLeavesTheList() {
            asAdmin("DELETE", "/shelf/books/2", "");

            assertThat(page("?size=3")).isEqualTo(new Page(List.of(1L, 3L, 4L), 1, 3, 24, 8));
        }

        @Test
        void aSecondDeleteOfTheSameIdIsNotFound() {
            asAdmin("DELETE", "/shelf/books/2", "");

            assertAnswer(asAdmin("DELETE", "/shelf/books/2", ""), 404, JSON,
                    "{\"error\":\"BOOK_NOT_FOUND\",\"message\":\"No book with id 2\"}");
        }

        @Test
        void aDeletedIdIsNotGivenAgainBeforeAReset() {
            asAdmin("POST", "/shelf/books", VALID);
            asAdmin("DELETE", "/shelf/books/26", "");

            assertThat(asAdmin("POST", "/shelf/books", VALID).header("Location"))
                    .contains("http://localhost:8080/shelf/books/27");
        }

        @Test
        void aResetRestoresADeletedBook() {
            asAdmin("DELETE", "/shelf/books/1", "");
            send("POST", "/shelf/reset", "");

            assertAnswer(get("/shelf/books/1"), 200, JSON, BOOK_1);
        }

        @Test
        void aDeleteOfAnIdThatIsNotAWholeNumberIsInvalid() {
            assertAnswer(asAdmin("DELETE", "/shelf/books/abc", ""), 400, JSON,
                    "{\"error\":\"INVALID_ID\",\"message\":\"The book id must be a whole number, was \\\"abc\\\"\"}");
        }

        @Test
        void theBugsOfAMissingBookLeaveADeleteOfItAlone() {
            ShelfResponse response =
                    asAdmin("DELETE", "/shelf/books/99", "", "X-Academy-Bug: lesson-01-missing-200-empty");

            assertAnswer(response, 404, JSON, "{\"error\":\"BOOK_NOT_FOUND\",\"message\":\"No book with id 99\"}");
        }

        @Test
        void bookThreeIsReadWhenBookFourIsGone() {
            asAdmin("DELETE", "/shelf/books/4", "");

            assertAnswer(get("/shelf/books/3"), 200, JSON, BOOK_3);
        }

        @ParameterizedTest
        @CsvSource({"lesson-02-bad-and-good-example-wrong-title, title, Status Codes Explained",
                "lesson-02-author-from-other-book, author, Georgi Stoyanov"})
        void aNextRowBugTakesTheFieldOfTheNextBookWhenBookFourIsGone(String bug, String field, String fromBookFive) {
            asAdmin("DELETE", "/shelf/books/4", "");

            assertThat(get("/shelf/books/3", "X-Academy-Bug: " + bug).bodyText())
                    .contains("\"" + field + "\":\"" + fromBookFive + "\"");
        }

        @ParameterizedTest
        @ValueSource(strings = {"lesson-02-bad-and-good-example-wrong-title", "lesson-02-author-from-other-book"})
        void aNextRowBugAnswersBookThreeWhenNoBookFollowsIt(String bug) {
            LongStream.rangeClosed(4, 25).forEach(id -> asAdmin("DELETE", "/shelf/books/" + id, ""));

            assertAnswer(get("/shelf/books/3", "X-Academy-Bug: " + bug), 200, JSON, BOOK_3);
        }
    }

    @Nested
    class Reset {

        @Test
        void resetAnswersNoContent() {
            assertStatusAlone(send("POST", "/shelf/reset", "{\"ignored\":true}"), 204);
        }
    }

    @Nested
    class TokenEndpoint {

        static final String INVALID =
                "{\"error\":\"INVALID_CREDENTIALS\",\"message\":\"Unknown username or wrong password\"}";
        static final String ADMIN = "{\"username\":\"admin\",\"password\":\"admin-pass\"}";

        @Test
        void aSeedUserGetsATokenForTheirRole() {
            ShelfResponse response = send("POST", "/shelf/auth/token", ADMIN, "Content-Type: application/json");

            assertThat(response.status()).as("status of the token answer").isEqualTo(200);
            assertThat(response.header("Content-Type")).as("Content-Type of the token answer").contains(JSON);
            assertThat(response.bodyText()).as("body of the token answer")
                    .contains("\"role\":\"ADMIN\"", "\"expiresIn\":3600");
        }

        @Test
        void theIssuedTokenNamesTheSeedUser() {
            String body = send("POST", "/shelf/auth/token", ADMIN, "Content-Type: application/json").bodyText();
            String token = body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");

            assertThat(tokens.userOf(token)).as("user of the issued token").contains(TokensTest.ADMIN);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   ", "{}", "{\"username\":", "[1]", "{\"username\":1,\"password\":2}",
                "{\"username\":\"admin\",\"password\":\"x\"}", "{\"username\":\"admin\"}",
                "{\"password\":\"admin-pass\"}"})
        void anythingButAMatchingPairOfStringsIsInvalidCredentials(String body) {
            assertAnswer(send("POST", "/shelf/auth/token", body, "Content-Type: application/json"), 401, JSON, INVALID);
        }

        @Test
        void aFormPostWithoutAQueryIsNeverReadAsJson() {
            assertAnswer(send("POST", "/shelf/auth/token", ADMIN, "Content-Type: application/x-www-form-urlencoded"),
                    401, JSON, INVALID);
        }

        @Test
        void aFormPostWithAQueryIsReadAsSent() {
            ShelfResponse response = send("POST", "/shelf/auth/token?a=b", ADMIN,
                    "Content-Type: application/x-www-form-urlencoded");

            assertThat(response.status()).isEqualTo(200);
        }

        @ParameterizedTest
        @ValueSource(strings = {"garbage", "application/json;charset=nope", "application/json;q=2"})
        void aContentTypeThatDoesNotParseIsUnsupported(String contentType) {
            ShelfResponse response = send("POST", "/shelf/auth/token", ADMIN, "Content-Type: " + contentType);

            assertAnswer(response, 415, JSON, routingError(415, "Unsupported Media Type", "/shelf/auth/token"));
            assertThat(response.headers())
                    .containsEntry("Accept", "text/plain, application/json, application/*+json, */*");
            assertThat(response.headers().sequencedKeySet())
                    .containsExactly("Accept", "Content-Type", IDENTITY.getKey());
        }

        @Test
        void anUnacceptableTypeIsReportedBeforeAnUnreadableOne() {
            ShelfResponse response = send("POST", "/shelf/auth/token", ADMIN, "Content-Type: garbage",
                    "Accept: application/xml");

            assertThat(response.status()).isEqualTo(406);
        }

        @Test
        void theBodyIsReadInTheCharsetTheContentTypeNames() {
            byte[] utf16 = "{\"username\":\"reader\",\"password\":\"reader-pass\"}".getBytes(StandardCharsets.UTF_16);
            ShelfRequest request = new ShelfRequest("POST", "/shelf/auth/token", "",
                    Map.of("Content-Type", List.of("application/json;charset=UTF-16")), utf16);

            assertThat(shelf.answer(request).status()).isEqualTo(200);
        }
    }

    @Nested
    class BugListing {

        @Test
        void theListingNamesEachBugOfTheItemWithItsHintUnlessHidden() {
            assertAnswer(get("/shelf/bugs?item=rest-assured/01-first-request/exercise-1"), 200, JSON,
                    "[{\"id\":\"lesson-01-missing-200-empty\","
                    + "\"hidden\":false,\"hint\":\"The service said 200 OK for a book that does not exist.\"},"
                    + "{\"id\":\"lesson-01-missing-500\",\"hidden\":false,"
                    + "\"hint\":\"An unknown id crashed the service. "
                    + "\\\"Not 200\\\" is not the same as \\\"the right error\\\".\"},"
                    + "{\"id\":\"lesson-01-missing-204\","
                    + "\"hidden\":false,\"hint\":\"204 means success with no content. "
                    + "A missing book is not a success.\"},"
                    + "{\"id\":\"lesson-01-hidden-bug-1\",\"hidden\":true}]");
        }

        @ParameterizedTest
        @ValueSource(strings = {"item=rest-assured/01-first-request/theory-1", "item=", "item",
                "item=rest-assured/01-first-request/exercise-1"
                        + "&item=rest-assured/01-first-request/bad-and-good-example-1"})
        void anItemWithoutBugsListsNothing(String query) {
            assertAnswer(get("/shelf/bugs?" + query), 200, JSON, "[]");
        }

        @Test
        void theItemIsReadAfterDecoding() {
            assertThat(get("/shelf/bugs?item=rest-assured%2F01-first-request%2Fexercise-1").bodyText())
                    .startsWith("[{\"id\":\"lesson-01-missing-200-empty\"");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/shelf/bugs", "/shelf/bugs?other=1", "/shelf/bugs?item=%zz",
                "/shelf/bugs?item=rest-assured/01-first-request/exercise-1&x=%zz",
                "/shelf/bugs?=x&item=rest-assured/01-first-request/exercise-1",
                "/shelf/bugs?item=rest-assured/01-first-request/exercise-1&x=%C3"})
        void aMissingItemOrAQueryThatDoesNotParseIsABadRequest(String target) {
            assertAnswer(get(target), 400, JSON, routingError(400, "Bad Request", "/shelf/bugs"));
        }
    }

    @Nested
    class AcceptedTypes {

        @ParameterizedTest
        @ValueSource(strings = {"*/*", "application/*", "application/json;q=0", "application/*+json", "",
                "text/xml, application/json;q=0.5", "Application/JSON", "*"})
        void anyRangeThatIncludesJsonIsAcceptable(String accept) {
            assertThat(get("/shelf/books/1", "Accept: " + accept).status()).isEqualTo(200);
        }

        @Test
        void everyAcceptHeaderCounts() {
            assertThat(get("/shelf/books/1", "Accept: text/xml", "Accept: application/json").status()).isEqualTo(200);
        }

        @ParameterizedTest
        @ValueSource(strings = {"application/xml", "text/plain", "application/problem+json", "garbage"})
        void aRangeThatExcludesJsonIsNotAcceptable(String accept) {
            assertThat(get("/shelf/books/1", "Accept: " + accept).status()).isEqualTo(406);
        }

        @Test
        void theTypeOfTheTextBugDoesNotChangeWhatIsAcceptable() {
            ShelfResponse response = get("/shelf/books/1", "Accept: text/plain",
                    "X-Academy-Bug: lesson-01-book-get-text-plain");

            assertThat(response.status()).isEqualTo(406);
        }
    }

    @Nested
    class TypesOfAnswers {

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {
                "application/json;charset=utf-8|application/json;charset=utf-8",
                "application/json;foo=bar;q=0.5|application/json;foo=bar"})
        void aSuccessTakesTheParametersOfTheJsonTypeTheClientNamed(String accept, String contentType) {
            assertAnswer(get("/shelf/books/1", "Accept: " + accept), 200, contentType, BOOK_1);
        }

        @Test
        void aWildcardRangeLendsNoParameters() {
            assertAnswer(get("/shelf/books/1", "Accept: */*;charset=UTF-8"), 200, JSON, BOOK_1);
        }

        @Test
        void theMostSpecificJsonRangeWins() {
            assertThat(get("/shelf/books/1", "Accept: */*, application/json, application/json;charset=UTF-8")
                    .header("Content-Type")).contains("application/json;charset=UTF-8");
        }

        @Test
        void aSuccessIsWrittenInTheCharsetTheClientNamed() {
            ShelfResponse response = get("/shelf/books/1", "Accept: application/json;charset=UTF-16BE");

            assertThat(response.header("Content-Type")).contains("application/json;charset=UTF-16BE");
            assertThat(new String(response.body(), StandardCharsets.UTF_16BE)).isEqualTo(BOOK_1);
        }

        @ParameterizedTest
        @ValueSource(strings = {"UTF-16", "UTF-32", "ISO-8859-1"})
        void aSuccessInACharsetJsonIsNotWrittenInIsABareServerError(String charset) {
            assertStatusAlone(get("/shelf/books/1", "Accept: application/json;charset=" + charset), 500);
        }

        @Test
        void usAsciiIsWrittenAsUtf8() {
            assertAnswer(get("/shelf/books/1", "Accept: application/json;charset=US-ASCII"), 200,
                    "application/json;charset=US-ASCII", BOOK_1);
        }

        @Test
        void everyNegotiatedSuccessTakesTheType() {
            String accept = "Accept: application/json;charset=UTF-8";

            assertThat(get("/shelf/books/999", accept, "X-Academy-Bug: lesson-01-missing-200-empty")
                    .header("Content-Type"))
                    .as("the empty object of lesson-01-missing-200-empty").contains("application/json;charset=UTF-8");
            assertThat(get("/shelf/bugs?item=rest-assured/01-first-request/bad-and-good-example-1", accept)
                    .header("Content-Type"))
                    .as("the bug listing").contains("application/json;charset=UTF-8");
            assertThat(send("POST", "/shelf/auth/token", TokenEndpoint.ADMIN, accept).header("Content-Type"))
                    .as("a token").contains("application/json;charset=UTF-8");
        }

        @Test
        void anErrorOfTheShelfKeepsPlainJson() {
            assertThat(get("/shelf/books/999", "Accept: application/json;charset=UTF-16").header("Content-Type"))
                    .contains(JSON);
        }

        @Test
        void aRoutingErrorTakesTheParametersOfTheJsonTypeTheClientNamed() {
            assertAnswer(get("/shelf/nothing", "Accept: application/json;charset=UTF-8"), 404,
                    "application/json;charset=UTF-8", routingError(404, "Not Found", "/shelf/nothing"));
        }

        @Test
        void aRoutingErrorInACharsetJsonIsNotWrittenInIsTheStatusAlone() {
            assertStatusAlone(get("/shelf/nothing", "Accept: application/json;charset=ISO-8859-1"), 404);
        }
    }
}

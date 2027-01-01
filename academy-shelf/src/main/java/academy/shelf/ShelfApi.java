package academy.shelf;

import academy.shelf.AcceptHeader.JsonType;
import academy.shelf.BookBody.Changes;
import academy.shelf.BookBody.HighestPrice;
import academy.shelf.BookBody.Limits;
import academy.shelf.BookBody.NewBook;
import academy.shelf.BookBody.Refused;
import academy.shelf.BookBody.TitleMeasure;
import academy.shelf.bug.PlantedBug;
import academy.shelf.bug.BugSelector;
import academy.shelf.bug.BugSelector.CorrectBuild;
import academy.shelf.bug.BugSelector.Selected;
import academy.shelf.bug.BugSelector.Unknown;
import com.fasterxml.jackson.annotation.JsonValue;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The Shelf over HTTP, on no web framework: one {@link ShelfRequest} in, one {@link ShelfResponse} out.
 * It decides everything a client sees: the planted bug a request selects, the Shelf so far (the books, which an
 * admin may change, the orders of signed-in users, reset and tokens, as courses/api-rest-assured/shelf/shelf-api.md
 * specifies them), the bug listing, the media type of each answer, and the answers for a missing path, a wrong
 * method or an unacceptable type, which keep the shape the Shelf's earlier web framework gave them; a server only
 * translates.
 */
public final class ShelfApi {

    /** The header on every answer that tells a client this is Kalinka's Shelf, not another program. */
    public static final String IDENTITY_HEADER = "X-Academy-Identity";
    public static final String IDENTITY = "kalinka";

    private static final String JSON = "application/json";
    private static final String BEARER = "Bearer ";
    private static final Pattern WHOLE_NUMBER = Pattern.compile("-?\\d+");
    private static final int ECHO_LIMIT = 80;
    private static final int STORED_TITLE_LENGTH = 20;
    // What the earlier framework answered to every CORS preflight, before any routing.
    private static final String PREFLIGHT_ALLOW = "GET, HEAD, POST, PUT, DELETE, OPTIONS, PATCH";
    // The types the earlier framework could read a request body as, named on a 415.
    private static final String READABLE_TYPES = "text/plain, application/json, application/*+json, */*";
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);
    private static final Map<Integer, String> REASONS = Map.of(400, "Bad Request", 404, "Not Found",
            405, "Method Not Allowed", 406, "Not Acceptable", 415, "Unsupported Media Type");

    // The body of a routing error, field for field as the earlier framework wrote it.
    private record RoutingError(String timestamp, int status, String error, String path) {
    }

    private final Shelf shelf;
    private final Tokens tokens;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().build();

    /** The Shelf with its seed data and no token issued yet. */
    public ShelfApi() {
        this(new Shelf(), new Tokens(), Clock.systemUTC());
    }

    ShelfApi(Shelf shelf, Tokens tokens, Clock clock) {
        this.shelf = shelf;
        this.tokens = tokens;
        this.clock = clock;
    }

    /** The Shelf's answer to one request, with the planted bug its {@code X-Academy-Bug} header selects. */
    public ShelfResponse answer(ShelfRequest request) {
        ShelfResponse response = switch (BugSelector.select(request.values(BugSelector.HEADER))) {
            case Unknown(String id) -> unknownBug(id);
            case CorrectBuild() -> route(request, Optional.empty());
            case Selected(PlantedBug bug) -> route(request, Optional.of(bug));
        };
        ShelfResponse identified = response.withHeader(IDENTITY_HEADER, IDENTITY);
        return request.method().equals("HEAD") ? identified.withoutBody() : identified;
    }

    private ShelfResponse unknownBug(String id) {
        // TEST-CONDITION-SHELF-03: an unknown ID is refused on every path, never answered as the bug-free Shelf.
        ShelfError error = ShelfError.of("UNKNOWN_BUG", "No planted bug has the id \"" + shown(id) + "\". Send no "
                + BugSelector.HEADER + " header for the bug-free Shelf.");
        return ShelfResponse.of(400, JSON + ";charset=UTF-8", json.writeValueAsBytes(error));
    }

    /** A value as an error message echoes it: whole up to 80 characters, else cut there and ended with "...". */
    static String shown(String value) {
        return value.length() > ECHO_LIMIT ? value.substring(0, ECHO_LIMIT) + "..." : value;
    }

    private ShelfResponse route(ShelfRequest request, Optional<PlantedBug> bug) {
        // The earlier framework's order: preflight, path, OPTIONS, method, media type, endpoint.
        if (isPreflight(request)) {
            return ShelfResponse.empty(200).withHeader("Allow", PREFLIGHT_ALLOW);
        }
        Optional<Endpoint.Match> match = Endpoint.find(request.segments());
        if (match.isEmpty()) {
            return routingError(404, request);
        }
        Endpoint endpoint = match.get().endpoint();
        if (request.method().equals("OPTIONS")) {
            return ShelfResponse.empty(200).withHeader("Allow", endpoint.allow())
                    .withHeader("Accept-Patch", "");
        }
        if (!endpoint.answers(request.method())) {
            return routingError(405, request).withFirstHeader("Allow", endpoint.allow());
        }
        AcceptHeader accept = AcceptHeader.of(request);
        if (!accept.allowsJson()) {
            return routingError(406, request).withFirstHeader("Accept", JSON);
        }
        Optional<ShelfResponse> refusal =
                changesABook(endpoint, request) ? adminRefusal(request, bug) : Optional.empty();
        if (refusal.isPresent()) {
            return refusal.get();
        }
        return switch (endpoint) {
            case BOOKS -> isRead(request) ? books(request, bug, accept) : create(request, bug, accept);
            case BOOK -> onABook(request, match.get().id().orElseThrow(), bug, accept);
            case RESET -> reset();
            case TOKEN -> token(request, accept);
            case BUGS -> bugs(request, accept);
            case ORDERS -> isRead(request) ? orders(request, bug, accept)
                    : signedIn(request, caller -> place(request, caller, bug, accept));
            case ORDER -> signedIn(request, caller -> order(match.get().id().orElseThrow(), caller, bug, accept));
        };
    }

    private static boolean isRead(ShelfRequest request) {
        return request.method().equals("GET") || request.method().equals("HEAD");
    }

    private static boolean changesABook(Endpoint endpoint, ShelfRequest request) {
        return (endpoint == Endpoint.BOOKS || endpoint == Endpoint.BOOK) && !isRead(request);
    }

    private Optional<ShelfResponse> adminRefusal(ShelfRequest request, Optional<PlantedBug> bug) {
        Optional<User> caller = caller(request);
        if (bug.isPresent() && leftOutOfTheCheck(bug.get(), request, caller)) {
            return Optional.empty();
        }
        if (caller.isEmpty()) {
            return Optional.of(refusedAsAReader(bug, request) ? forbiddenToChangeBooks() : unauthenticated());
        }
        if (caller.get().role() != Role.ADMIN) {
            return Optional.of(forbiddenToChangeBooks());
        }
        return Optional.empty();
    }

    private Optional<User> caller(ShelfRequest request) {
        // Only a valid token, sent after "Bearer " exactly as the Shelf API writes it, names a caller.
        return request.header("Authorization")
                .filter(authorization -> authorization.startsWith(BEARER))
                .flatMap(authorization -> tokens.userOf(authorization.substring(BEARER.length())));
    }

    private static boolean leftOutOfTheCheck(PlantedBug bug, ShelfRequest request, Optional<User> caller) {
        // The lesson 07 bugs that let one kind of caller through the check of one write. Only a book is deleted
        // and only the list of books takes a POST, so the method names the write.
        boolean sentNoHeader = request.header("Authorization").isEmpty();
        boolean reader = caller.map(User::role).equals(Optional.of(Role.READER));
        return switch (bug) {
            case LESSON_07_BAD_AND_GOOD_EXAMPLE_READER_CAN_DELETE -> reader && request.method().equals("DELETE");
            case LESSON_07_BAD_AND_GOOD_EXAMPLE_ANONYMOUS_CAN_DELETE ->
                    sentNoHeader && request.method().equals("DELETE");
            case LESSON_07_READER_CAN_CREATE -> reader && request.method().equals("POST");
            case LESSON_07_HIDDEN_BUG_1 -> sentNoHeader && request.method().equals("POST");
            default -> false;
        };
    }

    private static boolean refusedAsAReader(Optional<PlantedBug> bug, ShelfRequest request) {
        // The lesson 07 bugs of POST /books that refuse a request naming no caller as if a READER sent it.
        Optional<String> authorization = request.header("Authorization");
        boolean bearer = authorization.filter(value -> value.startsWith(BEARER)).isPresent();
        return request.method().equals("POST") && switch (bug.orElse(null)) {
            case LESSON_07_ANONYMOUS_GETS_403 -> authorization.isEmpty();
            // A token sent after "Bearer " that names no caller was never issued, or has expired.
            case LESSON_07_INVALID_TOKEN_GETS_403 -> bearer;
            case null, default -> false;
        };
    }

    private ShelfResponse forbiddenToChangeBooks() {
        return error(403, "FORBIDDEN", "Only an ADMIN may change books.");
    }

    private ShelfResponse unauthenticated() {
        return error(401, "UNAUTHENTICATED", "Send a valid token as Authorization: Bearer <token>.");
    }

    private static boolean isPreflight(ShelfRequest request) {
        return request.method().equals("OPTIONS") && request.header("Origin").isPresent()
                && request.header("Access-Control-Request-Method").isPresent();
    }

    private ShelfResponse books(ShelfRequest request, Optional<PlantedBug> bug, AcceptHeader accept) {
        Optional<String> unread = parameterReadUnderAnotherName(bug);
        Function<String, Optional<String>> parameter =
                name -> unread.equals(Optional.of(name)) ? Optional.empty() : request.parameter(name);
        return switch (BookQuery.read(parameter)) {
            case BookQuery.Refused(String message) -> error(400, "INVALID_PAGINATION", message);
            case BookQuery.Answerable(BookQuery query) -> pageAnswer(bookPage(query, bug), bug, accept);
        };
    }

    private static Optional<String> parameterReadUnderAnotherName(Optional<PlantedBug> bug) {
        // Two lesson 03 bugs read a parameter under another name, so the one the client sent is never read.
        return switch (bug.orElse(null)) {
            case LESSON_03_BAD_AND_GOOD_EXAMPLE_FILTER_IGNORED -> Optional.of("author");
            case LESSON_03_HIDDEN_BUG_1 -> Optional.of("size");
            case null, default -> Optional.empty();
        };
    }

    private BookPage bookPage(BookQuery query, Optional<PlantedBug> bug) {
        // The lesson 03 bugs of GET /books that change the page itself.
        List<Book> matches = query.matches(shelf.books());
        BookPage correct = BookPage.of(matches, query.page(), query.size());
        return switch (bug.orElse(null)) {
            case LESSON_03_BAD_AND_GOOD_EXAMPLE_FILTER_DROPS_LAST_MATCH -> query.author().isEmpty() || matches.isEmpty()
                    ? correct
                    : BookPage.of(matches.subList(0, matches.size() - 1), query.page(), query.size());
            case LESSON_03_PAGE_OFF_BY_ONE -> new BookPage(BookPage.slice(matches,
                    Math.max(0, BookPage.firstIndex(query.page(), query.size()) - 1), query.size()),
                    query.page(), query.size(), correct.total(), correct.totalPages());
            case LESSON_03_LAST_PAGE_DROPPED -> withOnlyFullPages(correct);
            case LESSON_03_TOTAL_IS_PAGE_COUNT -> new BookPage(correct.items(), correct.page(), correct.size(),
                    correct.items().size(), correct.totalPages());
            case null, default -> correct;
        };
    }

    private static BookPage withOnlyFullPages(BookPage correct) {
        // Whole-number division: a last page that is not full does not exist.
        int pages = correct.total() / correct.size();
        List<Book> items = correct.page() > pages ? List.of() : correct.items();
        return new BookPage(items, correct.page(), correct.size(), correct.total(), pages);
    }

    private ShelfResponse pageAnswer(BookPage page, Optional<PlantedBug> bug, AcceptHeader accept) {
        // The lesson 08 bugs of GET /books that break the page's schema, written field by field; the books and
        // the counts stay right.
        return switch (bug.orElse(null)) {
            case LESSON_08_TOTAL_AS_STRING -> ok(pageFields(page, eachOf(page, ShelfApi::fieldsOf),
                    String.valueOf(page.total())), accept);
            case LESSON_08_ITEM_MISSING_ISBN -> ok(
                    pageFields(page, withoutTheThirdIsbn(eachOf(page, ShelfApi::fieldsOf)), page.total()), accept);
            case LESSON_08_TAGS_NULL -> ok(pageFields(page, eachOf(page, book -> fieldsOf(book).reset(List.of("tags"))),
                    page.total()), accept);
            case LESSON_08_HIDDEN_BUG_1 -> ok(pageFields(page, eachOf(page,
                    book -> fieldsOf(book).with("isbn", hyphenated(book.isbn()))), page.total()), accept);
            case null, default -> ok(page, accept);
        };
    }

    private static List<BookFields> eachOf(BookPage page, Function<Book, BookFields> fields) {
        return page.items().stream().map(fields).toList();
    }

    private static SequencedMap<String, Object> pageFields(BookPage page, List<BookFields> items, Object total) {
        SequencedMap<String, Object> fields = new LinkedHashMap<>();
        fields.put("items", items);
        fields.put("page", page.page());
        fields.put("size", page.size());
        fields.put("total", total);
        fields.put("totalPages", page.totalPages());
        return fields;
    }

    private static List<BookFields> withoutTheThirdIsbn(List<BookFields> items) {
        // One record holds a null isbn, and nulls are left out of the JSON: the third of the page, when it has one.
        List<BookFields> changed = new ArrayList<>(items);
        if (changed.size() > 2) {
            changed.set(2, changed.get(2).without("isbn"));
        }
        return changed;
    }

    private static String hyphenated(String isbn) {
        // Data imported in its display format: the 13 digits as prefix, group, registrant, publication and check
        // digit, split 3-1-2-6-1 as the seed's digits read.
        return String.join("-", isbn.substring(0, 3), isbn.substring(3, 4), isbn.substring(4, 6),
                isbn.substring(6, 12), isbn.substring(12));
    }

    private ShelfResponse onABook(ShelfRequest request, String id, Optional<PlantedBug> bug, AcceptHeader accept) {
        return switch (request.method()) {
            case "PUT" -> withStoredBook(id, current -> replace(request, current, accept));
            case "PATCH" -> withStoredBook(id, current -> update(request, current, bug, accept));
            case "DELETE" -> withStoredBook(id, current -> delete(current, bug));
            default -> book(id, bug, accept);
        };
    }

    private ShelfResponse withStoredBook(String id, Function<Book, ShelfResponse> write) {
        // The order of the checks after the token: the id, then the book, then the write's own body.
        if (!WHOLE_NUMBER.matcher(id).matches()) {
            return invalidId("book", id);
        }
        Optional<Book> current = stored(id);
        return current.isPresent() ? write.apply(current.get()) : bookNotFound(id);
    }

    private ShelfResponse book(String id, Optional<PlantedBug> bug, AcceptHeader accept) {
        if (!WHOLE_NUMBER.matcher(id).matches()) {
            return invalidId("book", id);
        }
        Optional<Book> book = stored(id);
        return book.isPresent() ? found(book.get(), bug, accept) : notFound(id, bug, accept);
    }

    private Optional<Book> stored(String wholeNumber) {
        return idOf(wholeNumber).flatMap(shelf::book);
    }

    private static Optional<Long> idOf(String wholeNumber) {
        try {
            return Optional.of(Long.parseLong(wholeNumber));
        } catch (NumberFormatException _) {
            // A whole number too large for a long: nothing has it as its id (Shelf API: "however large").
            return Optional.empty();
        }
    }

    private ShelfResponse invalidId(String resource, String id) {
        return error(400, "INVALID_ID", "The " + resource + " id must be a whole number, was \"" + id + "\"");
    }

    private ShelfResponse bookNotFound(String id) {
        return error(404, "BOOK_NOT_FOUND", "No book with id " + id);
    }

    private ShelfResponse create(ShelfRequest request, Optional<PlantedBug> bug, AcceptHeader accept) {
        return switch (BookBody.whole(request.bodyText(), limitsUnder(bug))) {
            case Refused refused -> validationFailed(refused.error());
            // Judged before anything is stored: a charset JSON cannot be written in changes nothing.
            case NewBook book when accept.successType().isEmpty() -> ShelfResponse.empty(500);
            case NewBook book -> created(book, request, bug, accept);
        };
    }

    private static Limits limitsUnder(Optional<PlantedBug> bug) {
        // The lesson 05 bugs of POST /books judge a title or a price by other limits; PUT keeps the stated ones.
        BigDecimal lowest = Limits.STATED.lowestPrice();
        return switch (bug.orElse(null)) {
            case LESSON_05_BAD_AND_GOOD_EXAMPLE_PRICE_ZERO_ACCEPTED ->
                    new Limits(TitleMeasure.TRIMMED, 120, BigDecimal.ZERO, HighestPrice.INCLUDED);
            case LESSON_05_BAD_AND_GOOD_EXAMPLE_PRICE_MAX_EXCLUSIVE -> new Limits(TitleMeasure.TRIMMED, 120, lowest,
                    HighestPrice.EXCLUDED);
            case LESSON_05_TITLE_MAX_OFF_BY_ONE -> new Limits(TitleMeasure.TRIMMED, 121, lowest, HighestPrice.INCLUDED);
            case LESSON_05_TITLE_EMPTY_ACCEPTED ->
                    new Limits(TitleMeasure.EMPTY_SKIPPED, 120, lowest, HighestPrice.INCLUDED);
            case LESSON_05_TITLE_MAX_EXCLUSIVE -> new Limits(TitleMeasure.TRIMMED, 119, lowest, HighestPrice.INCLUDED);
            case LESSON_05_HIDDEN_BUG_1 -> new Limits(TitleMeasure.RAW_MINIMUM, 120, lowest, HighestPrice.INCLUDED);
            case null, default -> Limits.STATED;
        };
    }

    private ShelfResponse created(NewBook sent, ShelfRequest request, Optional<PlantedBug> bug, AcceptHeader accept) {
        // The lesson 04 bugs of POST /books change what is stored or how the reply names it; the reply's book is
        // always the one that was sent.
        Book stored = shelf.create(id -> storedUnder(bug, sent.withId(id)));
        if (bug.equals(Optional.of(PlantedBug.LESSON_04_BAD_AND_GOOD_EXAMPLE_NOT_PERSISTED))) {
            // A save rolled back after the reply was built: the id is used up and the book is gone.
            shelf.remove(stored.id());
        }
        String location = request.absoluteUrl("/shelf/books/" + locatedId(bug, stored.id())).toString();
        return success(createdStatus(bug), sent.withId(stored.id()), accept).withHeader("Location", location);
    }

    private static Book storedUnder(Optional<PlantedBug> bug, Book sent) {
        return switch (bug.orElse(null)) {
            case LESSON_04_BAD_AND_GOOD_EXAMPLE_TAGS_DROPPED -> new Book(sent.id(), sent.title(), sent.author(),
                    sent.isbn(), sent.price(), sent.stock(), List.of());
            case LESSON_04_TITLE_TRUNCATED -> new Book(sent.id(), firstTwenty(sent.title()), sent.author(), sent.isbn(),
                    sent.price(), sent.stock(), sent.tags());
            case LESSON_04_PRICE_ROUNDED -> new Book(sent.id(), sent.title(), sent.author(), sent.isbn(),
                    sent.price().setScale(0, RoundingMode.HALF_UP), sent.stock(), sent.tags());
            case null, default -> sent;
        };
    }

    private static String firstTwenty(String title) {
        // A stored column shorter than the rule allows cuts the text without an error.
        return title.substring(0, Math.min(title.length(), STORED_TITLE_LENGTH));
    }

    private static long locatedId(Optional<PlantedBug> bug, long id) {
        // The address built from a counter read before the insert names the book before the new one.
        return bug.equals(Optional.of(PlantedBug.LESSON_04_LOCATION_WRONG_ID)) ? id - 1 : id;
    }

    private static int createdStatus(Optional<PlantedBug> bug) {
        return bug.equals(Optional.of(PlantedBug.LESSON_04_HIDDEN_BUG_1)) ? 200 : 201;
    }

    private ShelfResponse replace(ShelfRequest request, Book current, AcceptHeader accept) {
        return switch (BookBody.whole(request.bodyText())) {
            case Refused refused -> validationFailed(refused.error());
            case NewBook book when accept.successType().isEmpty() -> ShelfResponse.empty(500);
            case NewBook book -> changed(shelf.replace(book.withId(current.id())), current, accept);
        };
    }

    private ShelfResponse update(ShelfRequest request, Book current, Optional<PlantedBug> bug, AcceptHeader accept) {
        return switch (BookBody.patch(request.bodyText())) {
            case Refused refused -> validationFailed(refused.error());
            case Changes changes when accept.successType().isEmpty() -> ShelfResponse.empty(500);
            case Changes changes -> updated(changes, current, bug, accept);
        };
    }

    private ShelfResponse updated(Changes changes, Book current, Optional<PlantedBug> bug, AcceptHeader accept) {
        // The lesson 06 bugs of PATCH /books/{id}.
        return switch (bug.orElse(null)) {
            case LESSON_06_PATCH_NOT_SAVED -> ok(changes.appliedTo(current), accept);
            case LESSON_06_PATCH_AS_PUT -> resetBy(changes, current, accept);
            case null, default -> changed(shelf.update(current.id(), changeUnder(bug, changes)), current, accept);
        };
    }

    private ShelfResponse resetBy(Changes changes, Book current, AcceptHeader accept) {
        // A whole new object built from the request is saved over the old one: every field it does not send is reset.
        Optional<Book> stored = shelf.updateResetting(current.id(), changes::appliedTo, changes.unsent());
        return stored.isPresent() ? ok(fieldsOf(stored.get()).reset(changes.unsent()), accept)
                : bookNotFound(String.valueOf(current.id()));
    }

    private static UnaryOperator<Book> changeUnder(Optional<PlantedBug> bug, Changes sent) {
        return switch (bug.orElse(null)) {
            case LESSON_06_PATCH_IGNORES_ZERO -> new Changes(sent.title(), sent.author(), sent.isbn(), sent.price(),
                    sent.stock().filter(stock -> stock != 0), sent.tags())::appliedTo;
            case LESSON_06_PATCH_TAGS_APPENDED -> book -> new Changes(sent.title(), sent.author(), sent.isbn(),
                    sent.price(), sent.stock(), sent.tags().map(tags -> appended(book.tags(), tags))).appliedTo(book);
            case LESSON_06_HIDDEN_BUG_1 -> new Changes(sent.title(), sent.author(), sent.isbn(), sent.price(),
                    sent.stock(), Optional.of(sent.tags().orElse(List.of())))::appliedTo;
            case null, default -> sent::appliedTo;
        };
    }

    private static List<String> appended(List<String> stored, List<String> sent) {
        return Stream.concat(stored.stream(), sent.stream()).toList();
    }

    private ShelfResponse changed(Optional<Book> stored, Book current, AcceptHeader accept) {
        // Empty only when another request deleted the book after withStoredBook found it.
        return stored.isPresent() ? ok(stored.get(), accept) : bookNotFound(String.valueOf(current.id()));
    }

    private ShelfResponse delete(Book current, Optional<PlantedBug> bug) {
        // The lesson 06 bugs of DELETE /books/{id}.
        return switch (bug.orElse(null)) {
            case LESSON_06_BAD_AND_GOOD_EXAMPLE_SOFT_DELETE -> ShelfResponse.empty(204);
            case LESSON_06_BAD_AND_GOOD_EXAMPLE_DELETE_WRONG_ID -> removed(previousRow(current));
            case null, default -> removed(current);
        };
    }

    private ShelfResponse removed(Book book) {
        // False only when another request deleted the book after withStoredBook found it.
        return shelf.remove(book.id()) ? ShelfResponse.empty(204) : bookNotFound(String.valueOf(book.id()));
    }

    private Book previousRow(Book book) {
        // A removal by list position instead of by id takes the row before: the previous book in id order.
        // With no book before this one, the position lands on the book itself.
        return shelf.books().stream().filter(other -> other.id() < book.id()).reduce((first, second) -> second)
                .orElse(book);
    }

    private ShelfResponse validationFailed(ShelfError error) {
        return ShelfResponse.of(400, JSON, json.writeValueAsBytes(error));
    }

    private ShelfResponse found(Book book, Optional<PlantedBug> bug, AcceptHeader accept) {
        if (bug.equals(Optional.of(PlantedBug.LESSON_06_PATCH_AS_PUT))) {
            return ok(fieldsOf(book).reset(shelf.resetFieldsOf(book.id())), accept);
        }
        if (book.id() == 1) {
            return bookOne(book, bug, accept);
        }
        if (book.id() == 3) {
            return bookThree(book, bug, accept);
        }
        return ok(book, accept);
    }

    private ShelfResponse bookOne(Book book, Optional<PlantedBug> bug, AcceptHeader accept) {
        // The lesson 01 bugs and the lesson 08 pair bugs of GET /books/1.
        return switch (bug.orElse(null)) {
            case LESSON_01_BOOK_GET_500 -> error(500, "INTERNAL_ERROR", "Unexpected server error");
            case LESSON_01_BOOK_GET_TEXT_PLAIN -> ShelfResponse.of(200, "text/plain", json.writeValueAsBytes(book));
            case LESSON_08_BAD_AND_GOOD_EXAMPLE_PRICE_AS_STRING -> ok(
                    fieldsOf(book).with("price", book.price().toPlainString()), accept);
            case LESSON_08_BAD_AND_GOOD_EXAMPLE_ID_MISSING -> ok(fieldsOf(book).without("id"), accept);
            case null, default -> ok(book, accept);
        };
    }

    private ShelfResponse bookThree(Book book, Optional<PlantedBug> bug, AcceptHeader accept) {
        // The lesson 02 bugs of GET /books/3.
        return switch (bug.orElse(null)) {
            case LESSON_02_BAD_AND_GOOD_EXAMPLE_WRONG_TITLE ->
                    ok(fieldsOf(book).with("title", nextRow(book).title()), accept);
            case LESSON_02_BAD_AND_GOOD_EXAMPLE_AUTHOR_EMPTY -> ok(fieldsOf(book).with("author", ""), accept);
            case LESSON_02_ISBN_DROPPED -> ok(fieldsOf(book).without("isbn"), accept);
            case LESSON_02_STOCK_AS_STRING -> ok(fieldsOf(book).with("stock", String.valueOf(book.stock())), accept);
            case LESSON_02_AUTHOR_FROM_OTHER_BOOK -> ok(fieldsOf(book).with("author", nextRow(book).author()), accept);
            case LESSON_02_HIDDEN_BUG_1 -> ok(fieldsOf(book).with("title", book.title() + " "), accept);
            case null, default -> ok(book, accept);
        };
    }

    private Book nextRow(Book book) {
        // A lookup by list position instead of by id lands on the next row: the next book in id order.
        // With no book after this one, the lookup finds nothing to mix in and the book stays itself.
        return shelf.books().stream().filter(other -> other.id() > book.id()).findFirst().orElse(book);
    }

    // A book's JSON fields by name, in the order the book is written, so one of them can change.
    private record BookFields(@JsonValue SequencedMap<String, Object> fields) {

        BookFields with(String name, Object value) {
            SequencedMap<String, Object> changed = new LinkedHashMap<>(fields);
            changed.replace(name, value);
            return new BookFields(changed);
        }

        BookFields reset(List<String> names) {
            SequencedMap<String, Object> changed = new LinkedHashMap<>(fields);
            names.forEach(name -> changed.replace(name, null));
            return new BookFields(changed);
        }

        BookFields without(String name) {
            SequencedMap<String, Object> changed = new LinkedHashMap<>(fields);
            changed.remove(name);
            return new BookFields(changed);
        }
    }

    private static BookFields fieldsOf(Book book) {
        SequencedMap<String, Object> fields = new LinkedHashMap<>();
        fields.put("id", book.id());
        fields.put("title", book.title());
        fields.put("author", book.author());
        fields.put("isbn", book.isbn());
        fields.put("price", book.price());
        fields.put("stock", book.stock());
        fields.put("tags", book.tags());
        return new BookFields(fields);
    }

    private ShelfResponse notFound(String id, Optional<PlantedBug> bug, AcceptHeader accept) {
        // The lesson 01 bugs of an unknown id.
        return switch (bug.orElse(null)) {
            case LESSON_01_MISSING_200_EMPTY -> ok(Map.of(), accept);
            case LESSON_01_MISSING_500 -> error(500, "INTERNAL_ERROR", "Unexpected server error");
            case LESSON_01_MISSING_204 -> ShelfResponse.empty(204);
            case LESSON_01_HIDDEN_BUG_1 -> error(400, "INVALID_ID", "Book id must be a number");
            case null, default -> bookNotFound(id);
        };
    }

    private ShelfResponse orders(ShelfRequest request, Optional<PlantedBug> bug, AcceptHeader accept) {
        // The lesson 08 access bugs of the list: one answers a caller who sent no token, one lists every order.
        if (bug.equals(Optional.of(PlantedBug.LESSON_08_HIDDEN_BUG_12)) && request.header("Authorization").isEmpty()) {
            return success(200, List.of(), accept);
        }
        boolean everyOrder = bug.equals(Optional.of(PlantedBug.LESSON_08_HIDDEN_BUG_13));
        return signedIn(request, caller ->
                success(200, everyOrder ? shelf.orders() : shelf.ordersOf(caller.username()), accept));
    }

    private ShelfResponse signedIn(ShelfRequest request, Function<User, ShelfResponse> answer) {
        // On the bug-free Shelf every orders path takes a valid token of any role, and none answers 403 (Shelf API,
        // Orders).
        return caller(request).map(answer).orElseGet(this::unauthenticated);
    }

    private ShelfResponse place(ShelfRequest request, User caller, Optional<PlantedBug> bug, AcceptHeader accept) {
        if (accept.successType().isEmpty()) {
            // Judged before the body: an order a charset JSON cannot be written in is never placed.
            return ShelfResponse.empty(500);
        }
        return switch (shelf.place(caller.username(), pricingUnder(bug), stockingUnder(bug),
                books -> OrderBody.read(request.bodyText(), books))) {
            case Shelf.Invalid(ShelfError error) -> validationFailed(error);
            case Shelf.OutOfStock(long bookId) ->
                    error(409, "OUT_OF_STOCK", "Not enough stock for book " + bookId + ".");
            case Shelf.Placed(Order order) -> success(201, order, accept)
                    .withHeader("Location", request.absoluteUrl("/shelf/orders/" + order.id()).toString());
        };
    }

    private static Pricing pricingUnder(Optional<PlantedBug> bug) {
        // The lesson 08 pricing bugs each break one step of the pricing rules.
        return switch (bug.orElse(null)) {
            case LESSON_08_HIDDEN_BUG_2 -> Pricing.DISCOUNT_ABOVE_THE_THRESHOLD;
            case LESSON_08_HIDDEN_BUG_3 -> Pricing.QUANTITY_UNREAD;
            case LESSON_08_HIDDEN_BUG_4 -> Pricing.DISCOUNT_CUT;
            case LESSON_08_HIDDEN_BUG_5 -> Pricing.FIRST_LINE_ONLY;
            case null, default -> Pricing.STATED;
        };
    }

    private static Stocking stockingUnder(Optional<PlantedBug> bug) {
        // The lesson 08 stock bugs each break one step of the stock rules.
        return switch (bug.orElse(null)) {
            case LESSON_08_HIDDEN_BUG_6 -> Stocking.NOT_LOWERED;
            case LESSON_08_HIDDEN_BUG_7 -> Stocking.UNCHECKED;
            case LESSON_08_HIDDEN_BUG_8 -> Stocking.LOWERED_TWICE;
            case LESSON_08_HIDDEN_BUG_9 -> Stocking.LOWERED_WHEN_REFUSED;
            case null, default -> Stocking.STATED;
        };
    }

    private ShelfResponse order(String id, User caller, Optional<PlantedBug> bug, AcceptHeader accept) {
        if (!WHOLE_NUMBER.matcher(id).matches()) {
            return invalidId("order", id);
        }
        Optional<Order> found = idOf(id).flatMap(shelf::order);
        if (found.isEmpty()) {
            return orderNotFound(id);
        }
        boolean own = found.get().owner().equals(caller.username());
        if (own && bug.orElse(null) == PlantedBug.LESSON_08_HIDDEN_BUG_14) {
            // The stock update runs where the owner's order is loaded, so each read lowers the stock once more.
            shelf.lowerAgain(found.get());
        }
        if (own || caller.role() == Role.ADMIN) {
            return success(200, found.get(), accept);
        }
        // On the bug-free Shelf another user's order gets the answer of a missing one, so the answer never tells it
        // exists (privacy rule). The lesson 08 access bugs of one order answer it otherwise.
        return switch (bug.orElse(null)) {
            case LESSON_08_HIDDEN_BUG_10 -> success(200, found.get(), accept);
            case LESSON_08_HIDDEN_BUG_11 -> error(403, "FORBIDDEN", "You may not read this order.");
            case null, default -> orderNotFound(id);
        };
    }

    private ShelfResponse orderNotFound(String id) {
        return error(404, "ORDER_NOT_FOUND", "No order with id " + id);
    }

    private ShelfResponse reset() {
        shelf.reset();
        return ShelfResponse.empty(204);
    }

    private ShelfResponse token(ShelfRequest request, AcceptHeader accept) {
        if (!request.hasReadableContentType()) {
            return routingError(415, request).withFirstHeader("Accept", READABLE_TYPES);
        }
        Optional<User> user = credentials(request)
                .flatMap(sent -> Tokens.signIn(sent.username(), sent.password()));
        if (user.isEmpty()) {
            return error(401, "INVALID_CREDENTIALS", "Unknown username or wrong password");
        }
        // Map.of on purpose: the key order of this answer has always varied from run to run.
        return ok(Map.of("token", tokens.issue(user.get()), "role", user.get().role().name(),
                "expiresIn", Tokens.EXPIRES_IN.toSeconds()), accept);
    }

    private record Credentials(String username, String password) {
    }

    private Optional<Credentials> credentials(ShelfRequest request) {
        String body = request.bodyText();
        if (body.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode node = json.readTree(body);
            JsonNode username = node.get("username");
            JsonNode password = node.get("password");
            if (username == null || password == null || !username.isString() || !password.isString()) {
                return Optional.empty();
            }
            return Optional.of(new Credentials(username.stringValue(), password.stringValue()));
        } catch (JacksonException _) {
            return Optional.empty();
        }
    }

    private ShelfResponse bugs(ShelfRequest request, AcceptHeader accept) {
        // Grading plumbing for the engine, not part of the Shelf the lessons test: the bugs of an
        // item in catalog order, each with its hint only when it is not hidden (GRADER-RULE-5).
        Optional<String> item = request.parameter("item");
        if (item.isEmpty()) {
            return routingError(400, request);
        }
        return ok(PlantedBug.of(item.get()).stream().map(ShelfApi::listed).toList(), accept);
    }

    private static Map<String, Object> listed(PlantedBug bug) {
        Map<String, Object> listed = new LinkedHashMap<>();
        listed.put("id", bug.id());
        listed.put("hidden", bug.hidden());
        bug.hint().ifPresent(hint -> listed.put("hint", hint));
        return listed;
    }

    private ShelfResponse routingError(int status, ShelfRequest request) {
        RoutingError error = new RoutingError(TIMESTAMP.format(clock.instant()), status, REASONS.get(status),
                request.path());
        // No JSON type acceptable, or a charset JSON is not written in: the status alone, as before.
        return AcceptHeader.of(request).errorBodyType()
                .map(type -> ShelfResponse.of(status, type.contentType(), type.encode(json.writeValueAsBytes(error))))
                .orElseGet(() -> ShelfResponse.empty(status));
    }

    private ShelfResponse ok(Object body, AcceptHeader accept) {
        return success(200, body, accept);
    }

    private ShelfResponse success(int status, Object body, AcceptHeader accept) {
        // The type the client named; a charset JSON is not written in failed with a bare 500 before.
        Optional<JsonType> type = accept.successType();
        return type.map(chosen -> ShelfResponse.of(status, chosen.contentType(),
                        chosen.encode(json.writeValueAsBytes(body))))
                .orElseGet(() -> ShelfResponse.empty(500));
    }

    private ShelfResponse error(int status, String code, String message) {
        return ShelfResponse.of(status, JSON, json.writeValueAsBytes(ShelfError.of(code, message)));
    }
}

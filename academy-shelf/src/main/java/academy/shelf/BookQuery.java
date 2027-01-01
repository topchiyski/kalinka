package academy.shelf;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * The page, the size and the author filter of {@code GET /shelf/books}, as the Shelf API's query
 * parameters for GET /books define them: a page of 1 or more (default 1), a size from 1 to 50
 * (default 10), and an author matched as a whole name in any case.
 */
record BookQuery(int page, int size, Optional<String> author) {

    private static final int FIRST_PAGE = 1;
    private static final int DEFAULT_SIZE = 10;
    private static final int LARGEST_SIZE = 50;
    private static final Pattern DIGITS = Pattern.compile("[0-9]+");

    /** What a request's query reads as: a query the Shelf answers, or the reason it refuses it. */
    sealed interface Reading permits Answerable, Refused {
    }

    record Answerable(BookQuery query) implements Reading {
    }

    /** The message of a {@code 400 INVALID_PAGINATION}. */
    record Refused(String message) implements Reading {
    }

    /** The query that {@code parameter}, a lookup of one query parameter by name, gives. */
    static Reading read(Function<String, Optional<String>> parameter) {
        Optional<String> page = parameter.apply("page");
        Optional<String> size = parameter.apply("size");
        if (page.isPresent() && !isWholeNumberWithin(page.get(), FIRST_PAGE, Integer.MAX_VALUE)) {
            return new Refused("The page must be a whole number of 1 or more, was \"" + ShelfApi.shown(page.get())
                    + "\"");
        }
        if (size.isPresent() && !isWholeNumberWithin(size.get(), 1, LARGEST_SIZE)) {
            return new Refused("The size must be a whole number from 1 to 50, was \"" + ShelfApi.shown(size.get())
                    + "\"");
        }
        return new Answerable(new BookQuery(page.map(Integer::parseInt).orElse(FIRST_PAGE),
                size.map(Integer::parseInt).orElse(DEFAULT_SIZE), parameter.apply("author")));
    }

    /** The books the author filter keeps, in the order given; every book when there is no filter. */
    List<Book> matches(List<Book> books) {
        return author.map(name -> books.stream().filter(book -> book.author().equalsIgnoreCase(name)).toList())
                .orElse(books);
    }

    private static boolean isWholeNumberWithin(String value, int lowest, int highest) {
        if (!DIGITS.matcher(value).matches()) {
            return false;
        }
        try {
            int number = Integer.parseInt(value);
            return number >= lowest && number <= highest;
        } catch (NumberFormatException _) {
            // Digits only, so the number is too large for an int: refused (Shelf API 1.4).
            return false;
        }
    }
}

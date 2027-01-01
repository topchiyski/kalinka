package academy.shelf;

import java.util.List;

/**
 * One page of books as {@code GET /shelf/books} answers it, its fields in the order of the Shelf
 * API's page of books. A page past the last one has no items.
 */
record BookPage(List<Book> items, int page, int size, int total, int totalPages) {

    /** Page {@code page} of {@code size} books out of {@code matches}, which are in id order. */
    static BookPage of(List<Book> matches, int page, int size) {
        return new BookPage(slice(matches, firstIndex(page, size), size), page, size, matches.size(),
                Math.ceilDiv(matches.size(), size));
    }

    /** The index of the first book of a page: a long, so the largest page times the largest size fits. */
    static long firstIndex(int page, int size) {
        return (long) (page - 1) * size;
    }

    /** At most {@code size} books of {@code matches}, from index {@code first} on. */
    static List<Book> slice(List<Book> matches, long first, int size) {
        return matches.stream().skip(first).limit(size).toList();
    }
}

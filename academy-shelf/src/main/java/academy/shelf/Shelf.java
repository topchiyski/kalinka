package academy.shelf;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * The Shelf's data: books and orders, reset to the seed by {@link #reset()} (Shelf API, Reset). It
 * depends on nothing outside {@code academy.shelf}, so the grading engine can start the Shelf alone,
 * in-process.
 */
final class Shelf {

    /** How placing an order ended. */
    sealed interface Placing permits Placed, OutOfStock, Invalid {
    }

    /** The order was stored and the stock lowered. */
    record Placed(Order order) implements Placing {
    }

    /** The lines of this book, the first in line order that does not fit, ask for more than its stock. */
    record OutOfStock(long bookId) implements Placing {
    }

    /** The body was refused with this error. */
    record Invalid(ShelfError error) implements Placing {
    }

    private final Map<Long, Book> books = new TreeMap<>();
    // The fields a planted bug reset, by book ID, until the book is written again.
    private final Map<Long, List<String>> resetFields = new HashMap<>();
    private final Map<Long, Order> orders = new TreeMap<>();
    private long nextBookId;
    private long nextOrderId;

    Shelf() {
        reset();
    }

    /**
     * Restores the seed data and forgets every order; the next book gets ID 26 (FUNCTIONAL-REQUIREMENT-21), the next
     * order ID 1.
     */
    synchronized void reset() {
        books.clear();
        resetFields.clear();
        orders.clear();
        SeedData.BOOKS.forEach(book -> books.put(book.id(), book));
        nextBookId = SeedData.NEXT_BOOK_ID;
        nextOrderId = SeedData.NEXT_ORDER_ID;
    }

    /**
     * Places the order a body asks for, in one locked step (Shelf API, Stock rules), priced and stocked as these say.
     * The body is judged against the books as they are inside the lock, so a book deleted a moment ago is no book.
     * As stated, each book's stock is checked against the sum of its lines, and lowered for all of them or for none.
     */
    synchronized Placing place(String owner, Pricing pricing, Stocking stocking,
                               Function<Set<Long>, OrderBody.Asked> judge) {
        return switch (judge.apply(Set.copyOf(books.keySet()))) {
            case OrderBody.Refused refused -> new Invalid(refused.error());
            case OrderBody.Lines asked -> placed(owner, asked.lines(), pricing, stocking);
        };
    }

    private Placing placed(String owner, List<OrderBody.Line> lines, Pricing pricing, Stocking stocking) {
        Map<Long, Long> wanted = lines.stream().collect(Collectors.groupingBy(OrderBody.Line::bookId,
                LinkedHashMap::new, Collectors.summingLong(OrderBody.Line::quantity)));
        Optional<Long> notEnough = stocking == Stocking.UNCHECKED ? Optional.empty() : firstBeyondItsStock(wanted);
        if (notEnough.isPresent()) {
            if (stocking == Stocking.LOWERED_WHEN_REFUSED) {
                lowerEachBookThatFits(wanted);
            }
            return new OutOfStock(notEnough.get());
        }
        Order order = Order.priced(nextOrderId++, owner, pricedLines(lines, pricing), pricing);
        wanted.forEach((id, quantity) -> lower(id, quantity * stocking.timesLowered()));
        orders.put(order.id(), order);
        return new Placed(order);
    }

    private Optional<Long> firstBeyondItsStock(Map<Long, Long> wanted) {
        return wanted.entrySet().stream().filter(book -> !fitsItsStock(book)).map(Map.Entry::getKey).findFirst();
    }

    private boolean fitsItsStock(Map.Entry<Long, Long> wantedOfABook) {
        return wantedOfABook.getValue() <= books.get(wantedOfABook.getKey()).stock();
    }

    private void lowerEachBookThatFits(Map<Long, Long> wanted) {
        wanted.entrySet().stream().filter(this::fitsItsStock).forEach(book -> lower(book.getKey(), book.getValue()));
    }

    private List<Order.Line> pricedLines(List<OrderBody.Line> lines, Pricing pricing) {
        return lines.stream()
                .map(line -> Order.Line.priced(line.bookId(), line.quantity(), books.get(line.bookId()).price(),
                        pricing))
                .toList();
    }

    private void lower(long bookId, long quantity) {
        books.computeIfPresent(bookId, (key, book) -> lowered(book, quantity));
    }

    private static Book lowered(Book book, long quantity) {
        return new Book(book.id(), book.title(), book.author(), book.isbn(), book.price(),
                Math.toIntExact(book.stock() - quantity), book.tags());
    }

    /** Lowers each book's stock by its quantity in this order once more, without a stock check. */
    synchronized void lowerAgain(Order order) {
        order.lines().forEach(line -> lower(line.bookId(), line.quantity()));
    }

    synchronized Optional<Order> order(long id) {
        return Optional.ofNullable(orders.get(id));
    }

    /** Every order of every user, in id order. */
    synchronized List<Order> orders() {
        return List.copyOf(orders.values());
    }

    /** The orders this user placed, in id order. */
    synchronized List<Order> ordersOf(String owner) {
        return orders.values().stream().filter(order -> order.owner().equals(owner)).toList();
    }

    synchronized Optional<Book> book(long id) {
        return Optional.ofNullable(books.get(id));
    }

    /** Every book, in id order. */
    synchronized List<Book> books() {
        return List.copyOf(books.values());
    }

    /** Stores the book made with the next ID; no ID is given twice before a reset. */
    synchronized Book create(LongFunction<Book> withId) {
        Book book = withId.apply(nextBookId++);
        books.put(book.id(), book);
        return book;
    }

    /** Stores the book in place of the one with its ID, if there is one; never creates a book. */
    synchronized Optional<Book> replace(Book book) {
        resetFields.remove(book.id());
        return Optional.ofNullable(books.computeIfPresent(book.id(), (id, old) -> book));
    }

    /** Stores the change of the book with this ID, if there is one, read and written in one step. */
    synchronized Optional<Book> update(long id, UnaryOperator<Book> change) {
        resetFields.remove(id);
        return Optional.ofNullable(books.computeIfPresent(id, (key, old) -> change.apply(old)));
    }

    /**
     * Stores a planted bug's change with the names of the fields it reset, in one locked step, so no
     * reader sees the changed book without them.
     */
    synchronized Optional<Book> updateResetting(long id, UnaryOperator<Book> change, List<String> reset) {
        Optional<Book> updated = update(id, change);
        updated.ifPresent(book -> resetFields.put(id, List.copyOf(reset)));
        return updated;
    }

    /** The fields a planted bug reset in the book with this ID; empty when none were. */
    synchronized List<String> resetFieldsOf(long id) {
        return resetFields.getOrDefault(id, List.of());
    }

    /** Removes the book with this ID; whether there was one. Its ID is not given again before a reset. */
    synchronized boolean remove(long id) {
        resetFields.remove(id);
        return books.remove(id) != null;
    }
}

package academy.shelf;

import java.math.BigDecimal;
import java.util.List;

/** The seed books and users, exactly as courses/api-rest-assured/shelf/shelf-api.md lists them. */
final class SeedData {

    /** After a reset, the next book created gets this ID (FUNCTIONAL-REQUIREMENT-21). */
    static final long NEXT_BOOK_ID = 26;

    /** After a reset, the next order placed gets this ID (Shelf API, Seed data). */
    static final long NEXT_ORDER_ID = 1;

    static final List<User> USERS = List.of(
            new User("reader", "reader-pass", Role.READER),
            new User("reader2", "reader2-pass", Role.READER),
            new User("admin", "admin-pass", Role.ADMIN));

    static final List<Book> BOOKS = List.of(
            book(1, "Testing in the Dark", "Mira Ivanova", "24.50", 12, "testing", "craft"),
            book(2, "The Flaky Test Field Guide", "Elena Petrova", "12.50", 3, "automation"),
            book(3, "Boundaries and Other Lies", "Petar Kolev", "18.90", 7, "test-design"),
            book(4, "Assertions You Can Trust", "Ana Dimitrova", "9.99", 100, "automation", "java"),
            book(5, "Status Codes Explained", "Georgi Stoyanov", "25.00", 1, "http"),
            book(6, "Exploring Without a Map", "Mira Ivanova", "31.00", 5, "exploratory"),
            book(7, "A Pocket Book of Oracles", "Ivan Georgiev", "11.15", 40, "test-design"),
            book(8, "Mutants in the Codebase", "Petar Kolev", "42.00", 9, "mutation-testing"),
            book(9, "JSON for Testers", "Nadia Hristova", "15.75", 20, "http", "json"),
            book(10, "Pagination Pitfalls", "Stefan Iliev", "8.40", 14, "http"),
            book(11, "Risk Before Coverage", "Mira Ivanova", "27.30", 6, "strategy"),
            book(12, "The Idempotent Mind", "Viktor Todorov", "19.99", 11, "http"),
            book(13, "Contract First", "Petar Kolev", "33.50", 4, "contracts"),
            book(14, "Tokens and Trust", "Daria Koleva", "22.00", 8, "security"),
            book(15, "Planted Bugs", "Boris Marinov", "14.20", 25, "mutation-testing"),
            book(16, "Notes From the Test Bench", "Mira Ivanova", "17.60", 10, "craft"),
            book(17, "Load Without Tears", "Kalina Vasileva", "38.00", 2, "performance"),
            book(18, "The Green Bar Illusion", "Todor Angelov", "12.50", 30, "automation"),
            book(19, "Equivalence Classes in Practice", "Yana Nikolova", "21.45", 12, "test-design"),
            book(20, "Headers Matter", "Pavel Ruschev", "10.10", 16, "http"),
            book(21, "Schemas Without Fear", "Sofia Mihaylova", "26.80", 5, "contracts", "json"),
            book(22, "Clean Test Data", "Rumen Dobrev", "16.30", 18, "test-data"),
            book(23, "The Accessible Tester", "Lora Pencheva", "29.90", 7, "accessibility"),
            book(24, "Debugging the Pipeline", "Hristo Kirov", "34.25", 3, "ci"),
            book(25, "Last Page Wins", "Desislava Bozhilova", "7.50", 22, "http"));

    private SeedData() {
    }

    private static Book book(long id, String title, String author, String price, int stock, String... tags) {
        return new Book(id, title, author, "97800000000%02d".formatted(id), new BigDecimal(price), stock,
                List.of(tags));
    }
}

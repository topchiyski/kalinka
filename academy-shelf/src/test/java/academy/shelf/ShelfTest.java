package academy.shelf;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The Shelf's data: the seed after a reset (FUNCTIONAL-REQUIREMENT-21), the ids of new books and money with two
 * decimals (FUNCTIONAL-REQUIREMENT-22).
 */
class ShelfTest {

    final Shelf shelf = new Shelf();

    static Book book(long id) {
        return new Book(id, "Oracles in Practice", "Iva Petkova", "9781111111112", new BigDecimal("12.99"), 3,
                List.of());
    }

    static OrderBody.Lines asked(OrderBody.Line... lines) {
        return new OrderBody.Lines(List.of(lines));
    }

    Shelf.Placing placedAsStated(String owner, OrderBody.Line... lines) {
        return shelf.place(owner, Pricing.STATED, Stocking.STATED, books -> asked(lines));
    }

    private Shelf.Placing placedWith(Stocking stocking, OrderBody.Line... lines) {
        return shelf.place("reader", Pricing.STATED, stocking, books -> asked(lines));
    }

    @Test
    void aNewShelfHoldsTheTwentyFiveSeedBooks() {
        assertThat(shelf.book(1)).as("book 1").map(Book::title).contains("Testing in the Dark");
        assertThat(shelf.book(25)).as("book 25").map(Book::title).contains("Last Page Wins");
        assertThat(shelf.book(26)).as("book 26").isEmpty();
    }

    @Test
    void theFirstBookCreatedOnANewShelfGetsId26() {
        assertThat(shelf.create(ShelfTest::book).id()).isEqualTo(26);
    }

    @Test
    void aCreatedBookIsStored() {
        Book created = shelf.create(ShelfTest::book);

        assertThat(shelf.book(26)).contains(created);
    }

    @Test
    void eachCreatedBookGetsTheNextId() {
        shelf.create(ShelfTest::book);

        assertThat(shelf.create(ShelfTest::book).id()).isEqualTo(27);
    }

    @Test
    void aResetMakesTheNextId26Again() {
        shelf.create(ShelfTest::book);
        shelf.reset();

        assertThat(shelf.create(ShelfTest::book).id()).isEqualTo(26);
    }

    @Test
    void aReplacementOfAStoredBookIsStored() {
        Book replacement = book(2);

        assertThat(shelf.replace(replacement)).as("the answer").contains(replacement);
        assertThat(shelf.book(2)).as("the stored book").contains(replacement);
    }

    @Test
    void aReplacementOfAMissingBookStoresNothing() {
        assertThat(shelf.replace(book(99))).as("the answer").isEmpty();
        assertThat(shelf.book(99)).as("the stored book").isEmpty();
    }

    @Test
    void anUpdateOfAStoredBookIsStored() {
        assertThat(shelf.update(2, stored -> book(stored.id()))).as("the answer").contains(book(2));
        assertThat(shelf.book(2)).as("the stored book").contains(book(2));
    }

    @Test
    void anUpdateOfAMissingBookStoresNothing() {
        assertThat(shelf.update(99, stored -> book(stored.id()))).as("the answer").isEmpty();
        assertThat(shelf.book(99)).as("the stored book").isEmpty();
    }

    @Test
    void aRemovedBookIsGone() {
        assertThat(shelf.remove(2)).as("the answer").isTrue();
        assertThat(shelf.book(2)).as("the stored book").isEmpty();
    }

    @Test
    void removingAMissingBookRemovesNothing() {
        assertThat(shelf.remove(99)).isFalse();
    }

    @Test
    void aRemovedIdIsNotGivenAgain() {
        shelf.remove(shelf.create(ShelfTest::book).id());

        assertThat(shelf.create(ShelfTest::book).id()).isEqualTo(27);
    }

    @Test
    void aBookHasNoResetFieldsUntilAnUpdateResetsSome() {
        assertThat(shelf.resetFieldsOf(2)).isEmpty();
    }

    @Test
    void anUpdateThatResetsFieldsStoresTheChange() {
        assertThat(shelf.updateResetting(2, stored -> book(stored.id()), List.of("title", "tags")))
                .as("the answer").contains(book(2));
        assertThat(shelf.book(2)).as("the stored book").contains(book(2));
    }

    @Test
    void anUpdateThatResetsFieldsRemembersThem() {
        shelf.updateResetting(2, stored -> book(stored.id()), List.of("title", "tags"));

        assertThat(shelf.resetFieldsOf(2)).as("the reset fields").containsExactly("title", "tags");
    }

    @Test
    void anUpdateThatResetsFieldsOfAMissingBookRemembersNothing() {
        assertThat(shelf.updateResetting(99, stored -> book(stored.id()), List.of("title"))).isEmpty();
        assertThat(shelf.resetFieldsOf(99)).isEmpty();
    }

    @Test
    void anUpdateForgetsTheResetFields() {
        shelf.updateResetting(2, stored -> book(stored.id()), List.of("title"));

        shelf.update(2, stored -> book(stored.id()));

        assertThat(shelf.resetFieldsOf(2)).isEmpty();
    }

    @Test
    void aReplacementForgetsTheResetFields() {
        shelf.updateResetting(2, stored -> book(stored.id()), List.of("title"));

        shelf.replace(book(2));

        assertThat(shelf.resetFieldsOf(2)).isEmpty();
    }

    @Test
    void aRemovalForgetsTheResetFields() {
        shelf.updateResetting(2, stored -> book(stored.id()), List.of("title"));

        shelf.remove(2);

        assertThat(shelf.resetFieldsOf(2)).isEmpty();
    }

    @Test
    void aResetForgetsTheResetFields() {
        shelf.updateResetting(2, stored -> book(stored.id()), List.of("title"));

        shelf.reset();

        assertThat(shelf.resetFieldsOf(2)).isEmpty();
    }

    @Test
    void aPlacedOrderGetsTheFirstOrderId() {
        Shelf.Placing placing = placedAsStated("reader", new OrderBody.Line(7, 5));

        assertThat(placing).as("the outcome of the first order on a new shelf").isInstanceOf(Shelf.Placed.class);
        assertThat(((Shelf.Placed) placing).order().id()).as("the id of the first order on a new shelf").isEqualTo(1);
    }

    @Test
    void aPlacedOrderIsStored() {
        Shelf.Placing placing = placedAsStated("reader", new OrderBody.Line(7, 5));

        assertThat(shelf.order(1).<Shelf.Placing>map(Shelf.Placed::new))
                .as("the stored order 1, set against the outcome of placing it").contains(placing);
    }

    @Test
    void anOrderBeyondTheStockOfOneBookIsRefusedNamingThatBook() {
        Shelf.Placing placing = placedAsStated("reader", new OrderBody.Line(7, 5), new OrderBody.Line(5, 2));

        assertThat(placing).as("the outcome of an order of 2 copies of book 5, which has 1")
                .isEqualTo(new Shelf.OutOfStock(5));
    }

    @Test
    void anOrderBeyondTheStockOfOneBookChangesNoBook() {
        placedAsStated("reader", new OrderBody.Line(7, 5), new OrderBody.Line(5, 2));

        assertThat(shelf.book(7)).as("the stock of book 7 after an order refused for book 5")
                .map(Book::stock).contains(40);
    }

    @Test
    void anOrderBeyondTheStockOfOneBookStoresNoOrder() {
        placedAsStated("reader", new OrderBody.Line(7, 5), new OrderBody.Line(5, 2));

        assertThat(shelf.order(1)).as("order 1 after an order refused for book 5").isEmpty();
    }

    @Test
    void aRefusedBodyIsPassedOn() {
        ShelfError error = new ShelfError("VALIDATION_FAILED", "The body must be a JSON object.", List.of());

        Shelf.Placing placing =
                shelf.place("reader", Pricing.STATED, Stocking.STATED, books -> new OrderBody.Refused(error));

        assertThat(placing).as("the outcome of an order whose body was refused").isEqualTo(new Shelf.Invalid(error));
    }

    @Test
    void aRefusedBodyStoresNoOrder() {
        ShelfError error = new ShelfError("VALIDATION_FAILED", "The body must be a JSON object.", List.of());

        shelf.place("reader", Pricing.STATED, Stocking.STATED, books -> new OrderBody.Refused(error));

        assertThat(shelf.order(1)).as("order 1 after an order whose body was refused").isEmpty();
    }

    @Test
    void theBodyIsJudgedAgainstTheBooksOnTheShelf() {
        shelf.remove(7);
        AtomicReference<Set<Long>> judgedAgainst = new AtomicReference<>(Set.of());

        shelf.place("reader", Pricing.STATED, Stocking.STATED, books -> {
            judgedAgainst.set(books);
            return asked(new OrderBody.Line(1, 1));
        });

        assertThat(judgedAgainst.get()).as("the books an order may name after book 7 was removed")
                .doesNotContain(7L).contains(1L, 25L);
    }

    @Test
    void theOrdersOfAnOwnerAreTheirsAloneInIdOrder() {
        placedAsStated("reader", new OrderBody.Line(7, 1));
        placedAsStated("reader2", new OrderBody.Line(7, 1));
        placedAsStated("reader", new OrderBody.Line(4, 1));

        assertThat(shelf.ordersOf("reader")).as("the ids of the orders of reader")
                .extracting(Order::id).containsExactly(1L, 3L);
    }

    @Test
    void everyOrderOfEveryOwnerIsListedInIdOrder() {
        placedAsStated("reader", new OrderBody.Line(7, 1));
        placedAsStated("reader2", new OrderBody.Line(7, 1));

        assertThat(shelf.orders()).as("the owners of every order, in id order")
                .extracting(Order::owner).containsExactly("reader", "reader2");
    }

    @Test
    void aResetForgetsAnOrderById() {
        placedAsStated("reader", new OrderBody.Line(7, 5));

        shelf.reset();

        assertThat(shelf.order(1)).as("order 1 looked up by id after a reset").isEmpty();
    }

    @Test
    void aResetEmptiesTheListOfOrders() {
        placedAsStated("reader", new OrderBody.Line(7, 5));

        shelf.reset();

        assertThat(shelf.orders()).as("the list of every order after a reset").isEmpty();
    }

    @Test
    void notLoweredStillPlacesTheOrder() {
        Shelf.Placing placing = placedWith(Stocking.NOT_LOWERED, new OrderBody.Line(7, 5));

        assertThat(placing).as("the outcome of an order when the stock is not lowered")
                .isInstanceOf(Shelf.Placed.class);
    }

    @Test
    void notLoweredLeavesTheStockWhenAnOrderIsPlaced() {
        placedWith(Stocking.NOT_LOWERED, new OrderBody.Line(7, 5));

        assertThat(shelf.book(7)).as("the stock of book 7 after an order of 5 that does not lower it")
                .map(Book::stock).contains(40);
    }

    @Test
    void uncheckedPlacesAnOrderBeyondTheStock() {
        Shelf.Placing placing = placedWith(Stocking.UNCHECKED, new OrderBody.Line(5, 2));

        assertThat(placing).as("the outcome of an unchecked order of 2 copies of book 5, which has 1")
                .isInstanceOf(Shelf.Placed.class);
    }

    @Test
    void uncheckedTakesTheStockBelowZeroForAnOrderBeyondIt() {
        placedWith(Stocking.UNCHECKED, new OrderBody.Line(5, 2));

        assertThat(shelf.book(5)).as("the stock of book 5 after an unchecked order of 2")
                .map(Book::stock).contains(-1);
    }

    @Test
    void loweredTwiceStillPlacesTheOrder() {
        Shelf.Placing placing = placedWith(Stocking.LOWERED_TWICE, new OrderBody.Line(7, 5), new OrderBody.Line(5, 1));

        assertThat(placing).as("the outcome of an order that lowers the stock twice")
                .isInstanceOf(Shelf.Placed.class);
    }

    @Test
    void loweredTwiceTakesTheQuantityOffBookSevenTwice() {
        placedWith(Stocking.LOWERED_TWICE, new OrderBody.Line(7, 5), new OrderBody.Line(5, 1));

        assertThat(shelf.book(7)).as("the stock of book 7 after an order of 5 lowered twice")
                .map(Book::stock).contains(30);
    }

    @Test
    void loweredTwiceTakesTheQuantityOffBookFiveTwice() {
        placedWith(Stocking.LOWERED_TWICE, new OrderBody.Line(7, 5), new OrderBody.Line(5, 1));

        assertThat(shelf.book(5)).as("the stock of book 5 after an order of 1 lowered twice")
                .map(Book::stock).contains(-1);
    }

    @Test
    void loweredTwiceStillRefusesAnOrderBeyondTheStock() {
        Shelf.Placing placing = placedWith(Stocking.LOWERED_TWICE, new OrderBody.Line(5, 2));

        assertThat(placing).as("the outcome of an order of 2 copies of book 5 lowered twice")
                .isEqualTo(new Shelf.OutOfStock(5));
    }

    @Test
    void loweredTwiceLeavesTheStockWhenItRefusesAnOrder() {
        placedWith(Stocking.LOWERED_TWICE, new OrderBody.Line(5, 2));

        assertThat(shelf.book(5)).as("the stock of book 5 after a refused order lowered twice")
                .map(Book::stock).contains(1);
    }

    @Test
    void loweredWhenRefusedStillRefusesTheOrder() {
        Shelf.Placing placing = placedWith(Stocking.LOWERED_WHEN_REFUSED,
                new OrderBody.Line(5, 2), new OrderBody.Line(7, 5));

        assertThat(placing).as("the outcome of an order beyond the stock of book 5, lowered when refused")
                .isEqualTo(new Shelf.OutOfStock(5));
    }

    @Test
    void loweredWhenRefusedLowersEveryBookThatFits() {
        placedWith(Stocking.LOWERED_WHEN_REFUSED, new OrderBody.Line(5, 2), new OrderBody.Line(7, 5));

        assertThat(shelf.book(7)).as("the stock of book 7, which fits, after an order refused for book 5")
                .map(Book::stock).contains(35);
    }

    @Test
    void loweredWhenRefusedLeavesTheBookThatDoesNotFit() {
        placedWith(Stocking.LOWERED_WHEN_REFUSED, new OrderBody.Line(5, 2), new OrderBody.Line(7, 5));

        assertThat(shelf.book(5)).as("the stock of book 5, which does not fit, after the refused order")
                .map(Book::stock).contains(1);
    }

    @Test
    void loweredWhenRefusedStillStoresNoOrder() {
        placedWith(Stocking.LOWERED_WHEN_REFUSED, new OrderBody.Line(5, 2), new OrderBody.Line(7, 5));

        assertThat(shelf.order(1)).as("order 1 after an order refused for book 5, lowered when refused").isEmpty();
    }

    @Test
    void loweredWhenRefusedPlacesAnOrderThatFits() {
        Shelf.Placing placing = placedWith(Stocking.LOWERED_WHEN_REFUSED, new OrderBody.Line(7, 5));

        assertThat(placing).as("the outcome of an order that fits, lowered when refused")
                .isInstanceOf(Shelf.Placed.class);
    }

    @Test
    void loweredWhenRefusedLowersTheStockOfAnOrderThatFitsAsStated() {
        placedWith(Stocking.LOWERED_WHEN_REFUSED, new OrderBody.Line(7, 5));

        assertThat(shelf.book(7)).as("the stock of book 7 after an order of 5 that fits, lowered when refused")
                .map(Book::stock).contains(35);
    }

    @Test
    void aPriceIsWrittenWithExactlyTwoDecimals() {
        Book book = new Book(1, "t", "a", "i", new BigDecimal("24.5"), 1, List.of());

        assertThat(book.price()).hasToString("24.50");
    }

    @Test
    void aPriceWithMoreThanTwoDecimalsIsRefusedNotRounded() {
        assertThatThrownBy(() -> new Book(1, "t", "a", "i", new BigDecimal("24.505"), 1, List.of()))
                .isInstanceOf(ArithmeticException.class);
    }
}

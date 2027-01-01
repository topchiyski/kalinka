# Solution: created book is stored as sent

> [Course](../README.md) · [Lesson 04](../lessons/04-creating-resources.md) · [Code](../src/solutions/java/academy/restassured/lesson04/CreateSolutionTest.java)

Try the exercise before reading this. The reasoning matters more than the code.

## Reference predictions

The question was: Shelf answers `201`, so name three ways the book it stored could differ from the book you sent. These are the conditions worth testing. Some of them have a planted bug in this lesson, and some do not.

- Nothing was stored, and the reply was built from your request.
- A field is stored changed: a long title cut short, a price rounded, spaces added or removed.
- A field you sent is missing from the stored book, such as the tags.
- A field you did not send is stored with a value you did not expect.
- The `Location` header points at another book, or at no book.
- The book is stored under an id that another book already has.
- A number comes back as text, or text comes back as a number.

A list that only matched the bugs of this lesson would be a guess at the catalog. Testing is about the rule, so list what the rule rules out.

## Reasoning path

1. **What does "created" promise?** Three things: the status says so (`201`), the server says where (`Location`), and the data is really there with the values you sent.
2. **One assertion per promise.** `statusCode(201)` for the first. Following `Location` tests the second and third together: a wrong location returns another book or a `404`.
3. **Expected values come from the record you sent,** so the test cannot compare the service with itself by accident.
4. **Choose data that can show a change.** The requirement gives a price with cents, so a rounding has something to show. The title is yours to choose: one longer than 20 characters gives a cut somewhere to show.
5. **Prices as `BigDecimal` on the read,** because `12.99` cannot be stored exactly as a `float` (lesson 02).

## Code

```java
NewBook book = new NewBook("Oracles in Practice, Second Edition", "Iva Petkova", "9781111111112",
        new BigDecimal("12.99"), 3, List.of());

String location =
    given().spec(systemUnderTest).body(book)
    .when().post("/books")
    .then().statusCode(201).extract().header("Location");

given().spec(systemUnderTest)
    .config(RestAssured.config().jsonConfig(jsonConfig().numberReturnType(BIG_DECIMAL)))
.when().get(location)
.then()
    .statusCode(200)
    .body("title", equalTo(book.title()))
    .body("isbn", equalTo(book.isbn()))
    .body("price", comparesEqualTo(book.price()));
```

## What each bug teaches

| Planted bug | A weaker test that misses it | Lesson |
|---|---|---|
| `lesson-04-location-wrong-id` | Checking only that `Location` is present | A header can be present and wrong. Following it is the check. |
| `lesson-04-title-truncated` | Sending a short title such as `"Test"` | The data you choose decides what you can catch. |
| `lesson-04-price-rounded` | Checking title and isbn only | Every field you send can be changed on the way in. Money is the field most worth checking. |

**The truncation bug.** Under `lesson-04-title-truncated` the stored title is cut to 20 characters, and the reply still shows it whole. The reference solution sends a title of 35 characters, "Oracles in Practice, Second Edition". The stored copy reads "Oracles in Practice,", so `equalTo(book.title())` on the `GET` fails. A test that sends `"Test"` lets this bug through. Lesson 05 is about that choice.

## The red test

The red test creates a book with price `12.99`, reads it back and compares the price with the literal `12.99`. On the bug-free Shelf it fails with this message:

```text
1 expectation failed.
JSON path price doesn't match.
Expected: <12.99>
  Actual: <12.99F>
```

**Diagnosis.** `// DIAGNOSIS: the test is wrong. Shelf stored 12.99, REST Assured read it as the float 12.99F, and the test compared it with the double 12.99.` Shelf follows the specification, so the fault is in the test. The `F` is the whole clue.

**Reference repair.** Read the price as `BigDecimal` and compare by value, as lesson 02 showed:

```java
given().spec(systemUnderTest)
    .config(RestAssured.config().jsonConfig(jsonConfig().numberReturnType(BIG_DECIMAL)))
.when().get(location)
.then()
    .statusCode(200)
    .body("title", equalTo(book.title()))
    .body("isbn", equalTo(book.isbn()))
    .body("price", comparesEqualTo(book.price()));
```

Deleting the price check also makes the test green. But then `lesson-04-price-rounded` escapes: the stored price is `13.00`, and nothing looks at it. Changing the literal to `12.99f` is green too, and here it still catches the rounding. It is green only because both sides were rounded to the same `float`. Neither side is exactly `12.99`, and a price the test computes, such as a sum, drifts. Keep money as `BigDecimal` from the request to the check.

Code: [`CreateDiagnosisSolutionTest`](../src/solutions/java/academy/restassured/lesson04/CreateDiagnosisSolutionTest.java)

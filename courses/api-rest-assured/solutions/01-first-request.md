# Solution: unknown book returns 404

> [Course](../README.md) · [Lesson 01](../lessons/01-first-request.md) · [Code](../src/solutions/java/academy/restassured/lesson01/FirstRequestSolutionTest.java)

Try the exercise before reading this. The reasoning matters more than the code.

## Reference predictions

The question was: name three wrong answers Shelf could give for a book that does not exist, each of which a careless test would accept. These are the conditions worth testing. Some of them have a planted bug in this lesson, and some do not.

- `200` with an empty object, or with another book.
- `500`, because the lookup crashed.
- `204` and no body.
- Another client error than `404`, such as `410 Gone`.
- `404`, but with a body that is not the documented error, or that is not JSON.
- A redirect, such as `302`, to a search page.

A list that only matched the bugs of this lesson would be a guess at the catalog. Testing is about the rule, so list what the rule rules out.

## Reasoning path

1. **Find the oracle.** The [specification](../shelf/shelf-api.md#books) row for `GET /books/{id}` lists `404 BOOK_NOT_FOUND` for an id that does not exist. That is the expected result. Not your intuition, not what the service happens to return today.
2. **Pick input that is certainly outside the data.** The seed data ends at id 25. `9999` cannot collide with a book another test created during the same run.
3. **Ask what broken behaviors are plausible.** The reference predictions above are that list. Each one is a mistake that real services ship.
4. **Choose the assertion that rejects them.** The exact code rejects every one of them but the `404` with a wrong body. That one needs a body check, which "Going further" and lesson 02 cover.

## Code

```java
given()
    .spec(systemUnderTest)
.when()
    .get("/books/9999")
.then()
    .statusCode(404);
```

## What each bug teaches

| Planted bug | A weaker test that misses it | Lesson |
|---|---|---|
| `lesson-01-missing-200-empty` | `assertNotNull(response)` | A response always exists. |
| `lesson-01-missing-500` | `statusCode(greaterThanOrEqualTo(400))` | "An error" and "the right error" are different claims. |
| `lesson-01-missing-204` | `statusCode(not(200))` | 204 is a success code too. "Not 200" lets it through. |

## The red test

The red test asks for `/books/none` and expects `404`. On the bug-free Shelf it fails with this message:

```text
1 expectation failed.
Expected status code <404> but was <400>.
```

**Diagnosis.** `// DIAGNOSIS: the test data is wrong. "none" is not a whole number, and the specification answers 400 for that.` Shelf is right, and the test asked a different question from the one the requirement asks.

**Reference repair.** Use a whole number that has no book, and keep the exact code:

```java
given()
    .spec(systemUnderTest)
.when()
    .get("/books/9999")
.then()
    .statusCode(404);
```

Changing the expected code to `400` would also make the test green. But it would then test another rule, the one for ids that are not numbers. It would let every bug of the exercise through, and the run would show each one as escaped. A red test is not fixed by making it ask less.

Code: [`FirstRequestDiagnosisSolutionTest`](../src/solutions/java/academy/restassured/lesson01/FirstRequestDiagnosisSolutionTest.java)

## Going further (optional)

The specification also says the error body has `"error": "BOOK_NOT_FOUND"`. Checking it would make the test sharper still; lesson 02 shows how. It is not needed to catch this lesson's bugs. That is a useful reminder: a test is only as sharp as the bugs it has to catch. You will rarely know all of them in advance.

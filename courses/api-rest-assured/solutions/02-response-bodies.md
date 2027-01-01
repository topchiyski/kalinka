# Solution: book 3 has exact values

> [Course](../README.md) · [Lesson 02](../lessons/02-response-bodies.md) · [Code](../src/solutions/java/academy/restassured/lesson02/ResponseBodySolutionTest.java)

Try the exercise before reading this. The reasoning matters more than the code.

## Reference predictions

The question was: book 3 comes back with every field present; name three ways its data could still be wrong. These are the conditions worth testing. Some of them have a planted bug in this lesson, and some do not.

- A field holds another book's value, such as the title or the author of the next row.
- A text field is empty, or is close to the seed text but not equal to it.
- A number arrives as a string, or a string as a number.
- A number is off by one, such as `stock` 6 or 8 instead of 7.
- The `isbn` has gained hyphens, or has lost a digit.

Outside the question, and still worth a check: a field is missing, or is `null`.

A list that only matched the bugs of this lesson would be a guess at the catalog. Testing is about the rule, so list what the rule rules out.

## Reasoning path

1. **Oracle.** The [seed data](../shelf/shelf-api.md#seed-data) row for id 3 gives every expected value.
2. **Status first.** If the status is wrong, the body checks would produce confusing messages. One line makes the failure clear.
3. **One `body(...)` per field, with the exact value and the exact type.** `isbn` is a string in the specification, `stock` is a number, so the matchers use `"9780000000003"` and `7`.
4. **Assert inside `then()`.** A field that went missing becomes `null`, and `equalTo("9780000000003")` fails with a clear message. Extracting values into Java variables first can crash instead (lesson mistake 2), and a crash does not count as a catch.

## Code

```java
given()
    .spec(systemUnderTest)
.when()
    .get("/books/3")
.then()
    .statusCode(200)
    .body("title", equalTo("Boundaries and Other Lies"))
    .body("author", equalTo("Petar Kolev"))
    .body("isbn", equalTo("9780000000003"))
    .body("stock", equalTo(7));
```

## What each bug teaches

| Planted bug | A weaker test that misses it | Lesson |
|---|---|---|
| `lesson-02-isbn-dropped` | Checking only title and author | Every field in the contract can disappear. Check the ones the requirement names. |
| `lesson-02-stock-as-string` | `body("stock", hasToString("7"))` | Converting to text before comparing hides type changes. |
| `lesson-02-author-from-other-book` | `body("author", not(emptyString()))` | A plausible value is not the right value. |

## The red test

The red test passes on the bug-free Shelf. It pulls `stock` into an `int` and `isbn` into a `String`, then compares them with plain JUnit asserts. The run prints these lines, among others (the second is shortened):

```text
  lesson-02-isbn-dropped                         ERRORED  Your test crashed instead of failing an assertion, so this does not count: NullPointerException: Cannot invoke "String.length()" because "isbn" is null
  lesson-02-stock-as-string                      ERRORED  Your test crashed instead of failing an assertion, so this does not count: ClassCastException: class java.lang.String cannot be cast to class java.lang.Integer
Lesson 02, red test 1: 2 of 4 bugs caught
```

**Diagnosis.** `// DIAGNOSIS: the test crashes under two bugs instead of failing an assertion. It reads stock into an int and calls isbn.length() before it compares anything.` Shelf is broken under those bugs, and the test saw it. But a crash is not a catch, so the run does not count them.

**Reference repair.** Move every check inside `then()`, and keep every check:

```java
given()
    .spec(systemUnderTest)
.when()
    .get("/books/3")
.then()
    .statusCode(200)
    .body("title", equalTo("Boundaries and Other Lies"))
    .body("author", equalTo("Petar Kolev"))
    .body("isbn", equalTo("9780000000003"))
    .body("stock", equalTo(7));
```

The length check goes, because `equalTo("9780000000003")` already rules out every wrong length. So the repair checks no less. Deleting the `stock` and `isbn` lines would also stop the crashes. But then the test says less, and two bugs escape. An error and a failure are different verdicts: only a failure is a catch.

Code: [`ResponseBodyDiagnosisSolutionTest`](../src/solutions/java/academy/restassured/lesson02/ResponseBodyDiagnosisSolutionTest.java)

## Going further (optional)

Four `body(...)` lines per book do not scale to a 30-field response. Lesson 08 replaces them with a JSON schema for structure plus a few value checks for meaning.

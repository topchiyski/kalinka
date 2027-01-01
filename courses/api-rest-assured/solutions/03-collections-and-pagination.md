# Solution: last page with size 7

> [Course](../README.md) · [Lesson 03](../lessons/03-collections-and-pagination.md) · [Code](../src/solutions/java/academy/restassured/lesson03/CollectionsSolutionTest.java)

Try the exercise before reading this. The reasoning matters more than the code.

## Reference predictions

The question was: name three ways the last page of a 25-book list could be wrong and still look like a page. These are the conditions worth testing. Some of them have a planted bug in this lesson, and some do not.

- The page starts one item too early or too late.
- The last page is empty, or the page count leaves it out.
- The last page is filled up to 7 items, with books from another page or with repeats.
- A counter describes this page instead of the whole list, such as `total` 4.
- The page uses, or reports, a size other than the one asked for.
- The items come in another order, such as by title instead of by id.
- The ids are right, and a field inside one of the books is wrong.

A list that only matched the bugs of this lesson would be a guess at the catalog. Testing is about the rule, so list what the rule rules out.

## Reasoning path

1. **Compute the oracle before you send anything.** Offset = (4 − 1) × 7 = 21, so the page starts after id 21: ids 22, 23, 24, 25. `totalPages` = ceiling(25 / 7) = 4. Writing this down first stops you from copying whatever the service returns into your assertion.
2. **One matcher for the items.** `contains(22, 23, 24, 25)` rejects a shifted start, a missing item, an extra item and a wrong order in one line.
3. **Check every counter the client relies on.** A UI uses `total` and `totalPages` to draw its page links. If they are wrong, users cannot reach page 4 at all, even though the items are right.
4. **Why `size` is in the assertions.** The response echoes the size the server used. The request asked for 7, so the answer must say 7.

## Code

```java
given()
    .spec(systemUnderTest)
    .queryParam("page", 4)
    .queryParam("size", 7)
.when()
    .get("/books")
.then()
    .statusCode(200)
    .body("items.id", contains(22, 23, 24, 25))
    .body("page", equalTo(4))
    .body("size", equalTo(7))
    .body("total", equalTo(25))
    .body("totalPages", equalTo(4));
```

## What each bug teaches

| Planted bug | A weaker test that misses it | Lesson |
|---|---|---|
| `lesson-03-page-off-by-one` | `body("items.id", hasItems(22, 23, 24, 25))` | "Contains at least" cannot see an extra item at the front. |
| `lesson-03-last-page-dropped` | `body("items.id", everyItem(greaterThan(21)))` and no counter | An empty list passes `everyItem`. Only the exact ids and the page count show the lost page. |
| `lesson-03-total-is-page-count` | Checking only `items` | Counters are part of the contract; clients build navigation from them. |

**The last-page bug.** Under `lesson-03-last-page-dropped` the page count is computed with whole-number division. `totalPages` is 3, and page 4 comes back with no items. The reference solution catches it as it stands: `contains(22, 23, 24, 25)` fails on the empty list, and `totalPages` 4 fails on 3.

## The red test

The red test asks for page 4 at size 7 and expects 7 books. On the bug-free Shelf it fails with this message:

```text
1 expectation failed.
JSON path items.size() doesn't match.
Expected: <7>
  Actual: <4>
```

**Diagnosis.** `// DIAGNOSIS: the test is wrong. 25 books do not divide by 7, so the last page holds 4 books, not 7.` Shelf follows the specification, so the fault is in the expected number.

**Reference repair.** Compute the page first, then check the exact ids instead of a count:

```java
given()
    .spec(systemUnderTest)
    .queryParam("page", 4)
    .queryParam("size", 7)
.when()
    .get("/books")
.then()
    .statusCode(200)
    .body("items.id", contains(22, 23, 24, 25))
    .body("page", equalTo(4))
    .body("size", equalTo(7))
    .body("total", equalTo(25))
    .body("totalPages", equalTo(4));
```

Deleting the count line would also make the test green. But then nothing checks the items, and `lesson-03-page-off-by-one` escapes: ids 21 to 25 come back, and every counter is still right. Changing 7 to 4 is green too, and catches that bug. But a count still cannot tell ids 18 to 21 from ids 22 to 25, and the exact ids can. Compute the expected result before you send anything, and check the items themselves.

Code: [`CollectionsDiagnosisSolutionTest`](../src/solutions/java/academy/restassured/lesson03/CollectionsDiagnosisSolutionTest.java)

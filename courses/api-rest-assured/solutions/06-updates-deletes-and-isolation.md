# Solution: a PATCH changes only the fields it sends

> [Course](../README.md) · [Lesson 06](../lessons/06-updates-deletes-and-isolation.md) · [Code](../src/solutions/java/academy/restassured/lesson06/UpdateSolutionTest.java)

Try the exercise before reading this. The reasoning matters more than the code.

## Reference predictions

The question was: Shelf answers `200` to `{"stock": 0}`, so what could happen to the stored book that the reply would not show? These are the conditions worth testing. Some of them have a planted bug in this lesson, and some do not.

- A field you did not send is changed, for example the title becomes `null`.
- The reply shows the new value, and the stored book keeps the old one.
- The `0` is treated as "no value" and ignored.
- For the exercise's second `PATCH`: a list you send is added to the stored list instead of replacing it.
- Another book changes instead of yours, or as well as yours.
- The price comes back rounded, or as another type.
- The book gets a new id, or drops out of `GET /books`.

A list that only matched the bugs of this lesson would be a guess at the catalog. Testing is about the rule, so list what the rule rules out.

## Reasoning path

1. **Own the data.** The test creates a fresh book with values chosen to be distinctive: stock 5, and a tag no seed book has. Nothing else reads or changes it.
2. **Send only the changed field.** `Map.of("stock", 0)` is a real partial update. Sending a full object would hide every "absent field" bug.
3. **Three places to look.** The response says what the server claims it did. The stored book, read with `GET`, shows what it did. The untouched fields show what it must not have done.
4. **Expected values come from `original`,** the record used to create the book, so there is one source of truth.
5. **Send the same list again.** A `PATCH` with the tags the book already has must leave them as they are. Check the whole list with `contains`, so an extra copy shows.

## Code

```java
NewBook original = new NewBook("Patch Me Carefully", "Iva Petkova", "9781111111114",
        new BigDecimal("21.40"), 5, List.of("keep-me"));
String location = createBook(systemUnderTest, original);

given().spec(systemUnderTest).body(Map.of("stock", 0))
.when().patch(location)
.then().statusCode(200).body("stock", equalTo(0));

given().spec(systemUnderTest).config(bigDecimals())
.when().get(location)
.then()
    .statusCode(200)
    .body("stock", equalTo(0))
    .body("title", equalTo(original.title()))
    .body("author", equalTo(original.author()))
    .body("isbn", equalTo(original.isbn()))
    .body("price", comparesEqualTo(original.price()))
    .body("tags", contains("keep-me"));

given().spec(systemUnderTest).body(Map.of("tags", List.of("keep-me")))
.when().patch(location)
.then().statusCode(200);

given().spec(systemUnderTest)
.when().get(location)
.then().statusCode(200).body("tags", contains("keep-me"));
```

## What each bug teaches

| Planted bug | A weaker test that misses it | Lesson |
|---|---|---|
| `lesson-06-patch-as-put` | Checking only `stock` | `PATCH` bugs live in the fields you did not send. |
| `lesson-06-patch-not-saved` | Checking only the `PATCH` response | The response is a claim. The `GET` is the evidence. |
| `lesson-06-patch-ignores-zero` | Patching stock to `3` | `0` is a boundary value, and code can mistake it for "no value". |
| `lesson-06-patch-tags-appended` | Sending the tags once and checking only that `keep-me` is among them | A list you send replaces the stored list. `contains` checks the whole list, so a second copy fails it. |

## The red test

The red test patches `/books/26` and reads it back. A comment says book 26 is "the book the create test before this one made". On the bug-free Shelf it fails at the first request:

```text
1 expectation failed.
Expected status code <200> but was <404>.
```

**Diagnosis.** `// DIAGNOSIS: the test setup is wrong. It patches book 26, which exists only if another test made it first, and Shelf is reset before every graded run.` Shelf is right to answer `404`: there is no book 26.

**Reference repair.** The test creates the book it changes, and uses its `Location` everywhere:

```java
String location = createBook(systemUnderTest, created);
```

Creating the book and keeping `/books/26` also goes green here. That is only because the reset makes the next id 26. Use the `Location`.

Pointing the test at seed book 1 instead does not work either. Book 1 is not the book the test describes, and changing seed data makes other tests depend on order. A test that needs another test's data fails for reasons that are not in the product.

Code: [`UpdateDiagnosisSolutionTest`](../src/solutions/java/academy/restassured/lesson06/UpdateDiagnosisSolutionTest.java)

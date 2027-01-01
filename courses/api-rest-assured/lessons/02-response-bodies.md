---
id: rest-assured/02-response-bodies
contract: 2
title: Right shape, wrong data
uses: JSON paths, matchers, exact decimals
course: rest-assured
order: 2
prerequisites: [rest-assured/01-first-request]
time: { study: 0.75, practice: 1.75 }
code: src/test/java/academy/restassured/lesson02
case: { source: "https://docs.x.com/fundamentals/x-ids", checked: 2026-12-01 }
claim: I can assert values and types in a JSON response, so a field with the right name but wrong content fails my test.
items:
  - { id: rest-assured/02-response-bodies/real-incident-1, type: real-incident }
  - { id: rest-assured/02-response-bodies/theory-1, type: theory }
  - { id: rest-assured/02-response-bodies/example-1, type: example }
  - { id: rest-assured/02-response-bodies/example-2, type: example }
  - id: rest-assured/02-response-bodies/bad-and-good-example-1
    type: bad-and-good-example
    visibleBugs: 2
  - { id: rest-assured/02-response-bodies/common-mistake-1, type: common-mistake }
  - { id: rest-assured/02-response-bodies/common-mistake-2, type: common-mistake }
  - { id: rest-assured/02-response-bodies/prediction-1, type: prediction }
  - id: rest-assured/02-response-bodies/exercise-1
    type: exercise
    visibleBugs: 3
    hiddenBugs: 1
  - { id: rest-assured/02-response-bodies/red-test-1, type: red-test, of: rest-assured/02-response-bodies/exercise-1 }
  - { id: rest-assured/02-response-bodies/solution-1, type: solution }
  - { id: rest-assured/02-response-bodies/takeaway-1, type: takeaway }
---

# 02 Right shape, wrong data

You will use: JSON paths, matchers, exact decimals

> [Course](../README.md) · [Shelf API](../shelf/shelf-api.md) · Previous: [01 The status code that lies](01-first-request.md) · Next: [03 Lists that lose, repeat or miscount](03-collections-and-pagination.md)

| | |
|---|---|
| **Prerequisites** | [Lesson 01](01-first-request.md) |
| **Why now** | Lesson 01 checked the server's summary; most bugs hide in the body, and lessons 03 to 08 all assert on body fields |
| **Time** | 0.75 h study + 1.75 h practice |
| **Code** | [`src/test/java/academy/restassured/lesson02`](../src/test/java/academy/restassured/lesson02) |

## Real incident

X, the service once called Twitter, documents how JavaScript can misread its IDs. They are 64-bit whole numbers, and JavaScript keeps only 53 bits of a whole number exactly. The documentation shows the number 10765432100123456789 printed back as 10765432100123458000. The v1.1 API returns each ID (identifier) twice, as a number in `id` and as a string in `id_str`. The documentation tells developers to always use the string.

This is the kind of bug this lesson is about: every field in place, and the wrong contents. Here the value was sent right and read wrong.

Source: [X developer documentation](https://docs.x.com/fundamentals/x-ids), X's own account, last opened 2026-12-01.

A type is part of the contract. The theory below shows how to check it.

## Objectives

1. **Write** body assertions that select a field with a JSON path and compare it with a Hamcrest matcher.
2. **Choose** a value check over a presence check for every field the requirement names.
3. **Explain** why a price is read as `BigDecimal` and compared with `comparesEqualTo`.
4. **Diagnose** a red run by reading each row it prints, and tell a failed assertion from a crash.

## Concepts

| Term | Definition |
|---|---|
| JSON | Text format for data: objects `{}`, arrays `[]`, strings, numbers, `true`/`false`, `null`. |
| JSON path (GPath) | The expression REST Assured uses to pick a value out of a body, for example `title` or `tags[0]`. REST Assured's syntax comes from Groovy's GPath. |
| Hamcrest matcher | An object that describes an expectation, such as `equalTo("x")` or `hasItem("y")`, and explains a mismatch when it fails. |
| Presence check | An assertion that a value exists (`notNullValue()`), without saying what it should be. |
| Value check | An assertion that a value equals what the specification says. |
| `BigDecimal` | Java's exact decimal number type, used for money. |
| `comparesEqualTo` | Matcher that compares numbers by value, so `24.5` and `24.50` count as equal. |

## Theory

A status code says "here is a book". The body says *which* book, and that is where most bugs live.

`body(path, matcher)` checks one field. The path selects the value; the matcher states the expectation.

```java
.then()
    .body("title", equalTo("Testing in the Dark"))   // a string
    .body("stock", equalTo(12))                      // a number, compared as Integer
    .body("tags", hasItem("craft"));                 // an array
```

There are two levels of strength. A **presence check** (`notNullValue()`) only rejects a missing field. A **value check** (`equalTo(...)`) rejects a missing field, a wrong value and a wrong type at once. The specification gives values, so test values.

Types count. JSON `24.50` and `"24.50"` are different things, and a client that expects a number breaks on a string. A value check with the right type catches that change; a check that converts everything to text first would not.

Decimals need care. By default REST Assured reads JSON decimals as Java `float`, which cannot store most prices exactly. For money, switch to `BigDecimal` and compare with `comparesEqualTo`, which ignores trailing zeros (`24.5` equals `24.50`).

## Worked examples

**Example 1: Exact values.** [`ResponseBodyExamplesTest.bookOneHasItsValues`](../src/test/java/academy/restassured/lesson02/ResponseBodyExamplesTest.java) checks four fields of book 1. Change `"craft"` to `"crafts"` and read the failure: REST Assured names the path, the expected value and the actual value.

**Example 2: Money as `BigDecimal`.**

```java
given()
    .spec(systemUnderTest)
    .config(RestAssured.config().jsonConfig(jsonConfig().numberReturnType(BIG_DECIMAL)))
.when()
    .get("/books/1")
.then()
    .body("price", comparesEqualTo(new BigDecimal("24.50")));
```

## Bad and good example

```java
// BAD: proves the fields exist, not that they are right.
.then()
    .body("title", notNullValue())
    .body("author", notNullValue());

// GOOD: states what the specification says book 3 is.
.then()
    .body("title", equalTo("Boundaries and Other Lies"))
    .body("author", equalTo("Petar Kolev"));
```

**Why.** The bad test is green when book 3 comes back with another book's title. It is also green when the author is an empty string, because `""` is not null. Both are real bugs, and both look fine to a presence check. The good test catches both because it says what the right answer is.

## Common mistakes

**Mistake 1: Comparing a price as a `double`.** `body("price", equalTo(24.5))` fails against the bug-free Shelf. REST Assured produced a `Float`, the test expected a `Double`, and they are never equal. The message shows `24.5` and `24.5F`: the `F` is the clue. Use `BigDecimal` and `comparesEqualTo`, as in example 2.

**Mistake 2: Extracting and then crashing.** `int stock = given().spec(systemUnderTest).get("/books/1").path("stock");` throws a `ClassCastException` if `stock` ever arrives as text. Kalinka reports such a run as `ERRORED`, not caught: a test that crashes has not detected anything, it has only stopped ([GRADER-RULE-3](../../../docs/testing/test-design/grading-engine.md#grading-rules)). Assert inside `then()`, where a mismatch becomes an assertion failure.

## Prediction

Book 3 comes back with every field present. Name three ways its data could still be wrong.

Write your three answers in the comment block at the top of the exercise, before you write any code. A guess made before the run makes the run's answer easier to remember. Nothing reads the block, nothing grades it, and skipping it costs nothing.

## Exercise

Open [`ResponseBodyExerciseTest`](../src/test/java/academy/restassured/lesson02/ResponseBodyExerciseTest.java). Replace the `// TODO`. If you wrote predictions, they go in the block above it first.

**Requirement:** `GET /books/3` returns book 3 exactly as the [seed data](../shelf/shelf-api.md#seed-data) says: title, author, isbn (the International Standard Book Number) and stock.

**Done when:** green on the bug-free Shelf, and the run prints `Lesson 02, exercise 1: 4 of 4 bugs caught`. One of the four bugs is hidden: it has no name and no hint. It is there to measure whether your test checks the rule, not only the bugs it was shown.

**Then compare.** The run names each bug your test caught or let through. Tick the predictions that match one. A bug you caught without predicting it: your test was better than your list. A bug you predicted and missed: your list was better than your test. The hidden bug has no name. You see only caught or escaped.

## Red test

Open [`ResponseBodyDiagnosisTest`](../src/test/java/academy/restassured/lesson02/ResponseBodyDiagnosisTest.java). Someone else wrote it for the same requirement. It passes on the bug-free Shelf, and the run still marks it red. Run it and read every row the run prints, not only the count. Why this item: most red tests you read at work were written by someone else.

1. Write one line after `// DIAGNOSIS:`. Say what is wrong and where: in Shelf, in the test, in its data or in its setup. Nothing reads that line.
2. Repair the test and run it again. The run checks your repair against the bugs of the exercise above.

A repair that deletes or loosens a check until the test is green lets a bug through, and the run says so. This item counts for nothing: not for completion and not on the skill card. It is checked only so that you get a true answer.

Solution: [reasoning and code](../solutions/02-response-bodies.md) (open after you have tried)

## Self-check

Pass standard: all three correct.

1. A response has `"stock": "7"`. Which of these catch it: `notNullValue()`, `equalTo(7)`, `equalTo("7")`? Explain each.
2. Why does `equalTo(24.5)` fail on a correct price, and what are two ways to fix it?
3. Write the assertion that book 1's tags contain both `testing` and `craft`, in any order.

## Takeaways

- Assert values, not presence. The specification gives you the values.
- Type is part of the contract: `7` is not `"7"`.
- Read money as `BigDecimal` and compare with `comparesEqualTo`.

## Claim

I can assert values and types in a JSON response, so a field with the right name but wrong content fails my test.

## Resources

- Real incident: [X developer documentation, X IDs](https://docs.x.com/fundamentals/x-ids). The organization's own account, last opened 2026-12-01.
- REST Assured usage guide, sections "Example 1: JSON" and "Note on floats and doubles": [github.com/rest-assured/rest-assured/wiki/Usage](https://github.com/rest-assured/rest-assured/wiki/Usage)
- Hamcrest tutorial, section "A tour of common matchers": [hamcrest.org/JavaHamcrest/tutorial](https://hamcrest.org/JavaHamcrest/tutorial)

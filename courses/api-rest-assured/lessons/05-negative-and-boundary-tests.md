---
id: rest-assured/05-negative-and-boundary-tests
contract: 2
title: Wrong at the edge of a rule
uses: partitions and boundaries, parameterized tests
course: rest-assured
order: 5
prerequisites: [rest-assured/04-creating-resources]
time: { study: 1.0, practice: 2.0 }
code: src/test/java/academy/restassured/lesson05
case: { source: "https://azure.microsoft.com/en-us/blog/summary-of-windows-azure-service-disruption-on-feb-29th-2012/", checked: 2026-12-02 }
claim: I can turn a length or range rule into partition and boundary cases.
items:
  - { id: rest-assured/05-negative-and-boundary-tests/real-incident-1, type: real-incident }
  - { id: rest-assured/05-negative-and-boundary-tests/theory-1, type: theory }
  - { id: rest-assured/05-negative-and-boundary-tests/example-1, type: example }
  - id: rest-assured/05-negative-and-boundary-tests/bad-and-good-example-1
    type: bad-and-good-example
    visibleBugs: 2
  - { id: rest-assured/05-negative-and-boundary-tests/common-mistake-1, type: common-mistake }
  - { id: rest-assured/05-negative-and-boundary-tests/common-mistake-2, type: common-mistake }
  - { id: rest-assured/05-negative-and-boundary-tests/prediction-1, type: prediction }
  - id: rest-assured/05-negative-and-boundary-tests/exercise-1
    type: exercise
    visibleBugs: 3
    hiddenBugs: 1
  - { id: rest-assured/05-negative-and-boundary-tests/red-test-1, type: red-test, of: rest-assured/05-negative-and-boundary-tests/exercise-1 }
  - { id: rest-assured/05-negative-and-boundary-tests/solution-1, type: solution }
  - { id: rest-assured/05-negative-and-boundary-tests/takeaway-1, type: takeaway }
---

# 05 Wrong at the edge of a rule

You will use: partitions and boundaries, parameterized tests

> [Course](../README.md) · [Shelf API](../shelf/shelf-api.md) · Previous: [04 Saved, or only said so](04-creating-resources.md) · Next: [06 Changed too much, too little, or the wrong thing](06-updates-deletes-and-isolation.md)

| | |
|---|---|
| **Prerequisites** | [Lesson 04](04-creating-resources.md) (creating books, the `NewBook` record) |
| **Why now** | You can create valid data; many production bugs are in how a service handles invalid data, and lessons 06 to 08 rely on boundary thinking |
| **Time** | 1.0 h study + 2.0 h practice |
| **Code** | [`src/test/java/academy/restassured/lesson05`](../src/test/java/academy/restassured/lesson05) |

## Real incident

On 29 February 2012, parts of Microsoft's Windows Azure cloud were disrupted. A certificate's end date was computed as "today plus one year". On leap day, that gave 29 February 2013, which does not exist. Certificate creation failed, and parts of the compute service stayed disrupted until 1 March.

This is the kind of bug this lesson is about: a rule that holds in the middle of its range and breaks at the edge.

Source: [Microsoft Azure blog](https://azure.microsoft.com/en-us/blog/summary-of-windows-azure-service-disruption-on-feb-29th-2012/), the company's own account, last opened 2026-12-02.

The date rule worked on every other day of the year. The theory below shows where to look for the day it does not.

## Objectives

1. **Design** test values for a length or range rule with equivalence partitioning and boundary value analysis, and label each value with the edge it tests.
2. **Implement** the design as one `@ParameterizedTest` with a `@MethodSource`.
3. **Write** negative tests that prove an invalid request is rejected with the expected status.
4. **Diagnose** a red parameterized test by reading which row failed and what it expected.

## Concepts

| Term | Definition |
|---|---|
| Negative test | A test that sends invalid input and expects a specific rejection. |
| Equivalence partition | A set of inputs the specification treats the same way, for example "price from 0.01 to 9999.99". One value per partition is assumed to represent all of them. |
| Boundary value | A value on or next to the edge of a partition, for example 0.00, 0.01, 9999.99, 10000.00. |
| Boundary value analysis (BVA) | Choosing test values at partition edges, because comparison mistakes (`>` instead of `>=`) live there. |
| Two-value BVA | For each boundary, test the value on it and the closest value on the other side. |
| `@ParameterizedTest` | JUnit annotation that runs one test method once per row of input. |
| `@MethodSource` | Supplies the rows from a static method that returns a `Stream<Arguments>`. |
| Green for the wrong reason | A negative test that passes because the request was invalid in a way you did not intend. |

## Theory

Developers write `price >= 0` when the rule says "at least 0.01". Or `stock < 10000` when it says "up to 10000". These mistakes are invisible in the middle of the range and obvious at its edges.

```mermaid
flowchart LR
  I1["invalid: below 0.01"] --- B1(("0.00 | 0.01")) --- V["valid: 0.01 to 9999.99"] --- B2(("9999.99 | 10000.00")) --- I2["invalid: above 9999.99"]
```

**Equivalence partitioning** splits the input into groups the specification treats alike. For the range part of the price rule, that is too low, valid and too high. **Boundary value analysis** then tests the edges of each group: the last valid value and the first invalid one on each side. For the price rule that gives four values: `0.00` (reject), `0.01` (accept), `9999.99` (accept), `10000.00` (reject). Four requests catch every inverted or off-by-one comparison on this range.

A parameterized test turns that table directly into code. Each row is one case with its expected outcome, and the IDE shows each row as its own result:

```java
@ParameterizedTest(name = "price {0} -> {1}")
@CsvSource({ "0.00, 400", "0.01, 201", "9999.99, 201", "10000.00, 400" })
void priceBoundaries(BigDecimal price, int expected, RequestSpecification systemUnderTest) { ... }
```

Negative tests need one extra check. A `400` only proves the request was rejected. If your test book also had a broken ISBN, the service rejected *that*, and your price test is green for the wrong reason. Start from a valid object, change exactly one field, and assert that the error names that field.

## Worked example

[`BoundaryExamplesTest.missingTitleIsRejected`](../src/test/java/academy/restassured/lesson05/BoundaryExamplesTest.java) sends a body without `title` and checks the reason:

```java
.then()
    .statusCode(400)
    .body("error", equalTo("VALIDATION_FAILED"))
    .body("fields.field", hasItem("title"));
```

## Bad and good example

```java
// BAD: one invalid value from the middle of nowhere.
given().spec(systemUnderTest).body(NewBook.valid().withPrice(new BigDecimal("-5")))
    .when().post("/books").then().statusCode(400);

// GOOD: the four boundary values, each with its expected status.
@ParameterizedTest(name = "price {0} -> {1}")
@CsvSource({ "0.00, 400", "0.01, 201", "9999.99, 201", "10000.00, 400" })
```

**Why.** `-5` is rejected by a correct rule, and also by `price >= 0` and by `price < 9999.99`. The bad test cannot tell them apart. The good test fails on `0.00` for the first bug and on `9999.99` for the second.

## Common mistakes

**Mistake 1: Partitions without boundaries.** Testing `-5`, `50` and `20000` covers every range partition and still misses every comparison bug. Partitions tell you *which* groups to test; boundaries tell you *where*.

**Mistake 2: Green for the wrong reason.** Building the invalid book by hand and getting one other field wrong. Use `NewBook.valid()` and change one field, then assert `fields.field` contains the field you broke.

## Prediction

The title rule says: 1 to 120 characters after trimming spaces. Name three values where a developer most likely got this rule wrong.

Write your three answers in the comment block at the top of the exercise, before you write any code. A guess made before the run makes the run's answer easier to remember. Nothing reads the block, nothing grades it, and skipping it costs nothing.

## Exercise

Open [`BoundaryExerciseTest`](../src/test/java/academy/restassured/lesson05/BoundaryExerciseTest.java). Replace the `// TODO`. If you wrote predictions, they go in the block above it first.

**Requirement** (from the [validation rules](../shelf/shelf-api.md#books)): `title` is required and must be 1 to 120 characters after trimming spaces. Whitespace only is invalid. A rejected `POST /books` answers `400 VALIDATION_FAILED` and names the field. Design the title values yourself and test them in one parameterized test.

**Done when:** green on the bug-free Shelf, and the run prints `Lesson 05, exercise 1: 4 of 4 bugs caught`. One of the four bugs is hidden: it has no name and no hint. It is there to measure whether your test checks the rule, not only the bugs it was shown.

**Then compare.** The run names each bug your test caught or let through. Tick the predictions that match one. A bug you caught without predicting it: your test was better than your list. A bug you predicted and missed: your list was better than your test. The hidden bug has no name. You see only caught or escaped.

## Red test

Open [`BoundaryDiagnosisTest`](../src/test/java/academy/restassured/lesson05/BoundaryDiagnosisTest.java). Someone else wrote it for the same requirement, and it is red on the bug-free Shelf. Run it and read the failure. Why this item: most red tests you read at work were written by someone else.

1. Write one line after `// DIAGNOSIS:`. Say what is wrong and where: in Shelf, in the test, in its data or in its setup. Nothing reads that line.
2. Repair the test and run it again. The run checks your repair against the bugs of the exercise above.

A repair that deletes or loosens a check until the test is green lets a bug through, and the run says so. This item counts for nothing: not for completion and not on the skill card. It is checked only so that you get a true answer.

Solution: [reasoning and code](../solutions/05-negative-and-boundary-tests.md) (open after you have tried)

## Self-check

Pass standard: all three correct.

1. List the boundary values for "stock is a whole number from 0 to 10000", with the expected status for each.
2. Your negative price test is green, and the error lists `isbn`. What happened, and how do you prevent it?
3. Why is `"   "` (three spaces) a separate partition for `title`, and not just "a 3-character title"?

## Takeaways

- For every range rule, test the last valid and the first invalid value on each side.
- Change one field of a valid object, and assert the error names that field.
- Write the table of test cases first, then turn it into a parameterized test.

## Claim

I can turn a length or range rule into partition and boundary cases.

## Resources

- Real incident: [Microsoft Azure, summary of the Windows Azure service disruption on 29 February 2012](https://azure.microsoft.com/en-us/blog/summary-of-windows-azure-service-disruption-on-feb-29th-2012/). The company's own account, last opened 2026-12-02.
- ISTQB Certified Tester Foundation Level syllabus v4.0, section 4.2 "Black-Box Test Techniques" (equivalence partitioning, boundary value analysis): [istqb.org](https://www.istqb.org/certifications/certified-tester-foundation-level-ctfl-v4-0/)
- JUnit User Guide, section "Parameterized Tests" (`@CsvSource`, `@MethodSource`): [docs.junit.org/current/user-guide](https://docs.junit.org/current/user-guide/)

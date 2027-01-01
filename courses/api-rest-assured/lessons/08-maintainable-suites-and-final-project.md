---
id: rest-assured/08-maintainable-suites-and-final-project
contract: 2
title: The contract that drifted, and the final project
uses: request and response specifications, JSON schemas
course: rest-assured
order: 8
prerequisites: [rest-assured/03-collections-and-pagination, rest-assured/06-updates-deletes-and-isolation, rest-assured/07-authentication-and-authorization]
time: { study: 1.0, practice: 2.0, project: 4.0 }
code: src/test/java/academy/restassured/lesson08
case: { source: "https://developers.facebook.com/blog/post/2020/07/13/bug-now-resolved-fb-ios-sdk-outage-causing-disruption-third-party-ios-apps/", checked: 2026-12-13 }
claim: I can pin a response's shape with a JSON schema, so a missing field, a wrong type or one broken list item fails my test.
items:
  - { id: rest-assured/08-maintainable-suites-and-final-project/real-incident-1, type: real-incident }
  - { id: rest-assured/08-maintainable-suites-and-final-project/theory-1, type: theory }
  - { id: rest-assured/08-maintainable-suites-and-final-project/example-1, type: example }
  - { id: rest-assured/08-maintainable-suites-and-final-project/example-2, type: example }
  - id: rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1
    type: bad-and-good-example
    visibleBugs: 2
  - { id: rest-assured/08-maintainable-suites-and-final-project/common-mistake-1, type: common-mistake }
  - { id: rest-assured/08-maintainable-suites-and-final-project/common-mistake-2, type: common-mistake }
  - { id: rest-assured/08-maintainable-suites-and-final-project/prediction-1, type: prediction }
  - id: rest-assured/08-maintainable-suites-and-final-project/exercise-1
    type: exercise
    visibleBugs: 3
    hiddenBugs: 1
  - { id: rest-assured/08-maintainable-suites-and-final-project/red-test-1, type: red-test, of: rest-assured/08-maintainable-suites-and-final-project/exercise-1 }
  - id: rest-assured/08-maintainable-suites-and-final-project/exercise-2
    type: exercise
    finalProject: true
    visibleBugs: 0
    hiddenBugs: 4
  - id: rest-assured/08-maintainable-suites-and-final-project/exercise-3
    type: exercise
    finalProject: true
    visibleBugs: 0
    hiddenBugs: 5
  - id: rest-assured/08-maintainable-suites-and-final-project/exercise-4
    type: exercise
    finalProject: true
    visibleBugs: 0
    hiddenBugs: 4
  - { id: rest-assured/08-maintainable-suites-and-final-project/solution-1, type: solution }
  - { id: rest-assured/08-maintainable-suites-and-final-project/solution-2, type: solution }
  - { id: rest-assured/08-maintainable-suites-and-final-project/solution-3, type: solution }
  - { id: rest-assured/08-maintainable-suites-and-final-project/solution-4, type: solution }
  - { id: rest-assured/08-maintainable-suites-and-final-project/takeaway-1, type: takeaway }
---

# 08 The contract that drifted, and the final project

You will use: request and response specifications, JSON schemas

> [Course](../README.md) · [Shelf API](../shelf/shelf-api.md) · Previous: [07 The wrong person got in](07-authentication-and-authorization.md) · Next: [course completion](../README.md#completion-rules)

| | |
|---|---|
| **Prerequisites** | [Lesson 03](03-collections-and-pagination.md) (collections), [Lesson 06](06-updates-deletes-and-isolation.md) (state changes), [Lesson 07](07-authentication-and-authorization.md) (signing in) |
| **Why now** | A response can change shape and still answer `200`. This lesson pins the shape, and keeps a big suite easy to change |
| **Time** | 1.0 h study + 2.0 h practice + 4.0 h final project |
| **Code** | [`src/test/java/academy/restassured/lesson08`](../src/test/java/academy/restassured/lesson08), schemas in [`src/test/resources/schemas`](../src/test/resources/schemas) |

## Real incident

On 6 May 2020, some iOS apps that used Facebook's software development kit (SDK) began to crash at launch. Developers' crash logs on the kit's issue tracker show it reading a true-or-false value where it expected a dictionary. In July 2020, Facebook wrote that a server change had triggered crashes in some iOS apps using the kit, "the second similar incident this year".

This incident shows the kind of bug this lesson is about: a response that changed shape.

Sources: [Facebook's developer blog, 13 July 2020](https://developers.facebook.com/blog/post/2020/07/13/bug-now-resolved-fb-ios-sdk-outage-causing-disruption-third-party-ios-apps/) and the kit's issues [1375](https://github.com/facebook/facebook-ios-sdk/issues/1375) and [1378](https://github.com/facebook/facebook-ios-sdk/issues/1378). Last opened 2026-12-13.

The theory below shows how to pin the shape of a response in a test.

## Objectives

1. **Reuse** a shared response specification such as `OK_JSON`, and logging that prints only failing exchanges.
2. **Write** a JSON schema for a response and validate it with `matchesJsonSchemaInClasspath`.
3. **Design** and write the tests for a feature from its specification alone (the final project).
4. **Diagnose** a red schema test by reading the validator's report: the keyword and the place in the body.

## Concepts

| Term | Definition |
|---|---|
| `RequestSpecBuilder` | Builds a reusable request specification (base settings, headers, auth). |
| `ResponseSpecBuilder` | Builds a reusable set of response expectations, such as "200 and JSON". |
| Composing specs | Building a spec on top of another with `addRequestSpecification`, for example the anonymous spec plus a reader token (`Shelf.signedInAs`). |
| `log().ifValidationFails()` | Prints the request or response only when an assertion fails, so passing runs stay quiet. |
| Deserialization | Turning JSON into a Java object, for example `extract().as(Book.class)`. |
| JSON Schema | A JSON document that describes the allowed structure of other JSON: required fields, types, patterns, ranges. The course writes draft-04 schemas, the draft the validator applies. |
| Structural check | An assertion about shape and types (schema). |
| Semantic check | An assertion about meaning and values (`equalTo`, calculations). |
| Tolerant reader | A client that ignores fields it does not know. Schemas for responses should allow extra fields for the same reason. |

## Theory

Thirty tests that each repeat `given().spec(systemUnderTest).header(...)` and `.statusCode(200).contentType(JSON)` are thirty places to fix when something changes. Specifications fix that: put shared setup in a request spec and shared expectations in a response spec.

```java
static final ResponseSpecification OK_JSON = new ResponseSpecBuilder()
        .expectStatusCode(200)
        .expectContentType(ContentType.JSON)
        .build();
```

For big responses, split the work between two kinds of check:

```mermaid
flowchart LR
  R["Response body"] --> S["Schema: structure<br/>required fields, types,<br/>patterns, ranges"]
  R --> V["Value checks: meaning<br/>this book, this total,<br/>this owner"]
```

A **schema** checks every field's presence and type in one line, and it checks every item of a list, not just the first. It cannot say that book 3's author is Petar Kolev, or that a page holds the right five books. **Value checks** carry the meaning. A good suite uses both: the schema as a safety net, a few exact values as the point of the test.

Write response schemas as a tolerant reader would: require what clients use, and do not forbid extra fields. A new optional field is a compatible change, and a test that fails on it trains people to ignore red builds.

Two more habits for suites you keep. First, `log().ifValidationFails()`, so a CI failure shows the exchange that broke. Second, helpers that assert their own steps (like `Shelf.createBook`), so a failed arrange step is reported where it happened.

## Worked examples

**Example 1: Specs, logging and a record.** [`MaintainableExamplesTest.bookOneAsRecord`](../src/test/java/academy/restassured/lesson08/MaintainableExamplesTest.java) uses `OK_JSON`, logs only on failure, and compares the whole book as a [`Book`](../src/test/java/academy/restassured/lesson08/Book.java) record. The record normalizes its price with `stripTrailingZeros()`, because `BigDecimal.equals` treats `24.5` and `24.50` as different. A `BigDecimal` field reads the price exactly; `bigDecimals()` changes only path reads such as `body("price", ...)`.

**Example 2: Schema validation.** `bookOneMatchesSchema` validates `GET /books/1` against [`book.schema.json`](../src/test/resources/schemas/book.schema.json) in one line:

```java
.then().spec(OK_JSON).body(matchesJsonSchemaInClasspath("schemas/book.schema.json"));
```

## Bad and good example

```java
// BAD: two values, nothing about structure.
.body("title", equalTo("Testing in the Dark"))
.body("author", equalTo("Mira Ivanova"));

// GOOD: the whole contract of the object in one line.
.body(matchesJsonSchemaInClasspath("schemas/book.schema.json"));
```

**Why.** The bad test is green when `price` turns into a string and when `id` disappears, because it never looks at either. Those are breaking changes for every client. The schema catches both. The reverse also holds: the schema alone would accept another book's title, which is why value checks stay in the suite.

## Common mistakes

**Mistake 1: Deserializing to check structure.** `extract().as(Book.class)` is not a structure check. If the price arrives as the text `"24.50"`, it still reads 24.50 and raises no error. Validate the schema first, deserialize second.

**Mistake 2: A schema that forbids everything new.** `"additionalProperties": false` on a response schema fails the build when the service adds an optional field. That is a compatible change. Forbid extra fields in *request* contracts if you must, not in what you read.

## Prediction

A page of books answers `GET /books?page=1&size=5`. Next week's release changes this response. Name three changes that would break a client and still answer `200`.

Write your three answers in the comment block at the top of the exercise, before you write any code. A guess made before the run makes the run's answer easier to remember. Nothing reads the block, nothing grades it, and skipping it costs nothing.

## Exercise 1

Open [`MaintainableExerciseTest`](../src/test/java/academy/restassured/lesson08/MaintainableExerciseTest.java) and the schema to complete, [`book-page.schema.json`](../src/test/resources/schemas/book-page.schema.json). Replace the `// TODO`. If you wrote predictions, they go in the block above it first.

**Requirement:** a page of books has the fields the [specification](../shelf/shelf-api.md#books) shows, and every book on it follows the book rules there. Write that as a schema. Validate `GET /books?page=1&size=5` against it.

**Done when:** green on the bug-free Shelf, and the run prints `Lesson 08, exercise 1: 4 of 4 bugs caught`. One of the four bugs is hidden: it has no name and no hint. It is there to measure whether your test checks the rule, not only the bugs it was shown.

**Then compare.** The run names each bug your test caught or let through. Tick the predictions that match one. A bug you caught without predicting it: your test was better than your list. A bug you predicted and missed: your list was better than your test. The hidden bug has no name. You see only caught or escaped.

## Red test

Open [`MaintainableDiagnosisTest`](../src/test/java/academy/restassured/lesson08/MaintainableDiagnosisTest.java) and its schema [`book-page-reading.schema.json`](../src/test/resources/schemas/book-page-reading.schema.json). Someone else wrote them for the same requirement, and the test is red on the bug-free Shelf. Open it after your own exercise has run. Run it and read the failure. Why this item: most red tests you read at work were written by someone else.

The validator's report is long. In it, `"pointer":""` means the top of the response body.

1. Write one line after `// DIAGNOSIS:`. Say what is wrong and where: in Shelf, in the test, in its data or in its setup. Nothing reads that line.
2. Repair the test and run it again. The run checks your repair against the bugs of the exercise above.

A repair that deletes or loosens a check until the test is green lets a bug through, and the run says so. Here, either half of the repair alone still catches all four bugs, which is luck of this bug set, not a safe habit. This item counts for nothing: not for completion and not on the skill card. It is checked only so that you get a true answer.

Solution 1: [reasoning and code](../solutions/08-maintainable-suites-and-final-project.md#solution-1-page-schema) (open after you have tried)

## Final project: Orders (exercises 2 to 4)

The course ends with the Orders feature, tested from its specification alone. Three areas: pricing (exercise 2), stock (exercise 3) and access (exercise 4). Four bugs each in pricing and access, five in stock. No names and no hints, so the count measures whether your tests cover the specification's rules.

1. Read the [Orders specification](../shelf/shelf-api.md#orders). It is the only source of truth.
2. Open [`OrdersFinalProjectTest`](../src/test/java/academy/restassured/lesson08/OrdersFinalProjectTest.java). Before any code, fill in the [table of test cases](05-negative-and-boundary-tests.md) at the top of each method: the rule, the input, the expected result. It is your prediction: it shows which rule has no row yet. Nothing reads it, and skipping it costs nothing.
3. Write the tests.
4. After a run you see a count and nothing else, for example `Lesson 08, exercise 2: 3 of 4 bugs caught`. Each bug in the count is one your tests found from the specification alone. When a count is short, go back to the specification and look for the rule that no test of yours covers.

**Done when:** each test is green on the bug-free Shelf. A test that is red there is not graded. The course page's [completion rules](../README.md#completion-rules) say which counts complete the course.

Solutions 2 to 4: the [solution](../solutions/08-maintainable-suites-and-final-project.md#final-project-orders) is always open, and opening it changes no count. It ends with the list of the thirteen bugs and where each one comes from.

## Self-check

Pass standard: all three correct.

1. Name one bug a schema catches that value checks on two fields miss, and one bug value checks catch that a schema misses.
2. Why should a response schema allow additional properties?
3. Why does each final project method start with a table of test cases, before any code?

## Takeaways

- Specs for repetition, schemas for structure, exact values for meaning.
- Validate before you deserialize; a crash is not a catch.
- When a count is short, look for a rule in the specification that has no row yet.

## Claim

I can pin a response's shape with a JSON schema, so a missing field, a wrong type or one broken list item fails my test.

## Resources

- Real incident: [Facebook's developer blog, 13 July 2020, on the iOS SDK crashes](https://developers.facebook.com/blog/post/2020/07/13/bug-now-resolved-fb-ios-sdk-outage-causing-disruption-third-party-ios-apps/), the kit's [changelog for release 7.0.1](https://raw.githubusercontent.com/facebook/facebook-ios-sdk/v7.0.1/CHANGELOG.md), and its issues [1375](https://github.com/facebook/facebook-ios-sdk/issues/1375) and [1378](https://github.com/facebook/facebook-ios-sdk/issues/1378). Facebook's own pages, last opened 2026-12-13.
- REST Assured usage guide, sections "Specification Re-use", "Logging" and "JSON Schema Validation": [github.com/rest-assured/rest-assured/wiki/Usage](https://github.com/rest-assured/rest-assured/wiki/Usage)
- JSON Schema, "Understanding JSON Schema" reference (types, `required`, `pattern`, `minimum`): [json-schema.org/understanding-json-schema](https://json-schema.org/understanding-json-schema)
- Martin Fowler, "TolerantReader": [martinfowler.com/bliki/TolerantReader.html](https://martinfowler.com/bliki/TolerantReader.html)

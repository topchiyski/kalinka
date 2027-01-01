---
id: rest-assured/04-creating-resources
contract: 2
title: Saved, or only said so
uses: POST with a record as the body, the Location header, read-after-write
course: rest-assured
order: 4
prerequisites: [rest-assured/02-response-bodies]
time: { study: 0.75, practice: 2.0 }
code: src/test/java/academy/restassured/lesson04
case: { source: "https://about.gitlab.com/blog/postmortem-of-database-outage-of-january-31/", checked: 2026-12-02 }
claim: I can read a created resource back from its Location header and catch a field that was not stored as sent.
items:
  - { id: rest-assured/04-creating-resources/real-incident-1, type: real-incident }
  - { id: rest-assured/04-creating-resources/theory-1, type: theory }
  - { id: rest-assured/04-creating-resources/example-1, type: example }
  - id: rest-assured/04-creating-resources/bad-and-good-example-1
    type: bad-and-good-example
    visibleBugs: 2
  - { id: rest-assured/04-creating-resources/common-mistake-1, type: common-mistake }
  - { id: rest-assured/04-creating-resources/common-mistake-2, type: common-mistake }
  - { id: rest-assured/04-creating-resources/prediction-1, type: prediction }
  - id: rest-assured/04-creating-resources/exercise-1
    type: exercise
    visibleBugs: 3
    hiddenBugs: 1
  - { id: rest-assured/04-creating-resources/red-test-1, type: red-test, of: rest-assured/04-creating-resources/exercise-1 }
  - { id: rest-assured/04-creating-resources/solution-1, type: solution }
  - { id: rest-assured/04-creating-resources/takeaway-1, type: takeaway }
---

# 04 Saved, or only said so

You will use: POST with a record as the body, the Location header, read-after-write

> [Course](../README.md) · [Shelf API](../shelf/shelf-api.md) · Previous: [03 Lists that lose, repeat or miscount](03-collections-and-pagination.md) · Next: [05 Wrong at the edge of a rule](05-negative-and-boundary-tests.md)

| | |
|---|---|
| **Prerequisites** | [Lesson 02](02-response-bodies.md) (body assertions, `BigDecimal` prices) |
| **Why now** | Lessons 01 to 03 only read data; lessons 05 to 08 create the data they test, so you need a reliable way to create and verify it |
| **Time** | 0.75 h study + 2.0 h practice |
| **Code** | [`src/test/java/academy/restassured/lesson04`](../src/test/java/academy/restassured/lesson04) |

## Real incident

On 31 January 2017, production data at GitLab was deleted by mistake. The regular backups then turned out not to exist. The backup tool had been failing on a version mismatch. The emails that reported each failure were rejected before anyone read them, and the storage bucket was empty. About six hours of data were lost: roughly 5,000 projects, 5,000 comments and 700 new user accounts.

This incident shows the kind of bug this lesson is about: a write that looked done and was not stored as intended.

Source: [GitLab postmortem](https://about.gitlab.com/blog/postmortem-of-database-outage-of-january-31/), the company's own account, last opened 2026-12-02.

The failure showed only when someone tried to read the backups. The theory below applies that to a create call.

## Objectives

1. **Write** a `POST` request whose JSON body is built from a Java record.
2. **Implement** the read-after-write pattern: create, follow the `Location` header, and verify what was stored.
3. **Diagnose** a red test by reading what its failure message says about the values it compared.

## Concepts

| Term | Definition |
|---|---|
| `POST` | HTTP method that asks the server to create something from the request body. |
| Request body | The data sent with a request; here, JSON describing a new book. |
| Java record | A compact immutable data class, for example `record NewBook(String title, ...)`. REST Assured turns it into JSON with Jackson. |
| Serialization | Turning a Java object into text such as JSON. |
| `201 Created` | Status code for "a new resource exists now". |
| `Location` header | Response header holding the URL of the new resource. |
| Echo | The response body of a create call, usually built from the request. |
| Read-after-write | Reading the resource back through a separate request to confirm the write happened. |
| `extract()` | REST Assured method that pulls a value (header, field) out of a response after the checks. |

## Theory

You send a new book with `POST /books`. Shelf answers `201`, a `Location` header and a body that looks just like your book. Was the book stored? The reply alone cannot say.

A create call makes a promise: "it exists now, and here is where to find it". Testing a create means testing the promise, not the reply.

```mermaid
sequenceDiagram
  participant T as Your test
  participant S as Shelf
  T->>S: POST /books {title, isbn, price...}
  S-->>T: 201, Location: .../books/26, echo body
  T->>S: GET .../books/26
  S-->>T: 200, stored book
  Note over T: compare stored values with what you sent
```

The `201` body is often built from your request. So it can look right while the stored book is different, or missing. That makes the echo the weakest evidence in the exchange. The `Location` header is stronger: it tells you where the server claims it put the book. The strongest evidence is a second, independent request to that location.

So the pattern is: send, check `201`, extract `Location`, `GET` it, and compare the stored values with what you sent. Build the request body as a record and reuse the same record for the expected values. Then the test cannot drift from itself.

```java
// src/test/java/academy/restassured/support/NewBook.java, reused by lessons 05 to 08
public record NewBook(String title, String author, String isbn,
                      BigDecimal price, int stock, List<String> tags) {}
```

Money goes in as `BigDecimal` too. A `double` like `12.99` serializes fine, but you compare it as `BigDecimal` on the way back. So keep one type end to end.

## Worked example

[`CreateExamplesTest.createAndReadBack`](../src/test/java/academy/restassured/lesson04/CreateExamplesTest.java):

```java
NewBook book = new NewBook("Test Doubles at Work", "Iva Petkova", "9781111111111",
        new BigDecimal("15.00"), 4, List.of("automation"));

String location =
    given().spec(systemUnderTest).body(book)
    .when().post("/books")
    .then()
        .statusCode(201)
        .header("Location", matchesPattern(".*/shelf/books/\\d+"))
        .extract().header("Location");

given().spec(systemUnderTest)
.when().get(location)
.then()
    .statusCode(200)
    .body("title", equalTo(book.title()))
    .body("tags", contains("automation"));
```

The `systemUnderTest` spec already sends `Content-Type: application/json`, and until lesson 07 it also carries an admin token, which `POST /books` requires.

## Bad and good example

```java
// BAD: trusts the reply.
given().spec(systemUnderTest).body(book).when().post("/books").then().statusCode(201);

// GOOD: trusts the data.
String location = given().spec(systemUnderTest).body(book).when().post("/books")
        .then().statusCode(201).extract().header("Location");
given().spec(systemUnderTest).when().get(location)
        .then().statusCode(200).body("tags", contains("automation"));
```

**Why.** A service that answers `201` without storing anything passes the bad test. So does a service that stores the book but drops its tags. The good test reads the book back, so it sees what the next user will see.

## Common mistakes

**Mistake 1: Hard-coding the new id.** After a reset the next id is 26, so `get("/books/26")` works in Kalinka. It breaks the day another test creates a book first, or when you run against a shared environment. Read the id from `Location`.

**Mistake 2: Asserting only the echo.** Checking `body("price", ...)` on the `201` response tells you the server can repeat what you said. It says nothing about storage. Assert on the `GET`.

## Prediction

Shelf answers `201`. Name three ways the book it stored could differ from the book you sent.

Write your three answers in the comment block at the top of the exercise, before you write any code. A guess made before the run makes the run's answer easier to remember. Nothing reads the block, nothing grades it, and skipping it costs nothing.

## Exercise

Open [`CreateExerciseTest`](../src/test/java/academy/restassured/lesson04/CreateExerciseTest.java). Replace the `// TODO`. If you wrote predictions, they go in the block above it first.

**Requirement:** `POST /books` with a valid book of your own stores the book as sent, and answers as the [specification](../shelf/shelf-api.md#books) says for a create. Use price `12.99`.

**Done when:** green on the bug-free Shelf, and the run prints `Lesson 04, exercise 1: 4 of 4 bugs caught`. One of the four bugs is hidden: it has no name and no hint. It is there to measure whether your test checks the rule, not only the bugs it was shown.

**Then compare.** The run names each bug your test caught or let through. Tick the predictions that match one. A bug you caught without predicting it: your test was better than your list. A bug you predicted and missed: your list was better than your test. The hidden bug has no name. You see only caught or escaped.

## Red test

Open [`CreateDiagnosisTest`](../src/test/java/academy/restassured/lesson04/CreateDiagnosisTest.java). Someone else wrote it for the same requirement, and it is red on the bug-free Shelf. Run it and read the failure. Why this item: most red tests you read at work were written by someone else.

1. Write one line after `// DIAGNOSIS:`. Say what is wrong and where: in Shelf, in the test, in its data or in its setup. Nothing reads that line.
2. Repair the test and run it again. The run checks your repair against the bugs of the exercise above.

A repair that deletes or loosens a check until the test is green lets a bug through, and the run says so. This item counts for nothing: not for completion and not on the skill card. It is checked only so that you get a true answer.

Solution: [reasoning and code](../solutions/04-creating-resources.md) (open after you have tried)

## Self-check

Pass standard: all three correct.

1. Give two reasons a `201` echo can be right while the stored data is wrong.
2. Your test reads the new book from `/books/26`, and it passes today. Why can it fail tomorrow?
3. Write the line that extracts the `Location` header after asserting `201`.

## Takeaways

- Verify a create by reading it back from `Location`, never by the echo alone.
- Build the request from a record and reuse it for the expected values.
- Never hard-code generated ids.

## Claim

I can read a created resource back from its Location header and catch a field that was not stored as sent.

## Resources

- Real incident: [GitLab, postmortem of database outage of January 31](https://about.gitlab.com/blog/postmortem-of-database-outage-of-january-31/). The company's own account, last opened 2026-12-02.
- REST Assured usage guide, sections "Object Mapping" (serialization) and "Extracting values from the Response after validation": [github.com/rest-assured/rest-assured/wiki/Usage](https://github.com/rest-assured/rest-assured/wiki/Usage)
- RFC 9110, section 15.3.2 "201 Created" and section 10.2.2 "Location": [rfc-editor.org/rfc/rfc9110](https://www.rfc-editor.org/rfc/rfc9110)

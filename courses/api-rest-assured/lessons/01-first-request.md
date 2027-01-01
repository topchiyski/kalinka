---
id: rest-assured/01-first-request
contract: 2
title: The status code that lies
uses: a first request, status codes, content types
course: rest-assured
order: 1
prerequisites: []
time: { study: 0.5, practice: 1.5 }
code: src/test/java/academy/restassured/lesson01
case: { source: "https://repost.aws/knowledge-center/s3-resolve-200-internalerror", checked: 2026-11-18 }
claim: I can write an API test that tells the right answer from a wrong status code.
items:
  - { id: rest-assured/01-first-request/real-incident-1, type: real-incident }
  - { id: rest-assured/01-first-request/theory-1, type: theory }
  - { id: rest-assured/01-first-request/example-1, type: example }
  - id: rest-assured/01-first-request/bad-and-good-example-1
    type: bad-and-good-example
    visibleBugs: 2
  - { id: rest-assured/01-first-request/common-mistake-1, type: common-mistake }
  - { id: rest-assured/01-first-request/common-mistake-2, type: common-mistake }
  - { id: rest-assured/01-first-request/prediction-1, type: prediction }
  - id: rest-assured/01-first-request/exercise-1
    type: exercise
    visibleBugs: 3
    hiddenBugs: 1
  - { id: rest-assured/01-first-request/red-test-1, type: red-test, of: rest-assured/01-first-request/exercise-1 }
  - { id: rest-assured/01-first-request/solution-1, type: solution }
  - { id: rest-assured/01-first-request/takeaway-1, type: takeaway }
---

# 01 The status code that lies

You will use: a first request, status codes, content types

> [Course](../README.md) · [Shelf API](../shelf/shelf-api.md) · Previous: none · Next: [02 Right shape, wrong data](02-response-bodies.md)

| | |
|---|---|
| **Prerequisites** | none inside the course; the [readiness check](../README.md#readiness-check) assumes you can write and run a JUnit test in IntelliJ |
| **Why now** | Every later lesson sends a request and checks a response; this lesson gives you both, plus the habit of asking "what would catch the bug?" |
| **Time** | 0.5 h study + 1.5 h practice |
| **Code** | [`src/test/java/academy/restassured/lesson01`](../src/test/java/academy/restassured/lesson01) |

## Real incident

Amazon S3 is a storage service with an HTTP API. Amazon's own help pages say that a request to copy a file can answer `200 OK` and still have failed. The error is inside the response body. Amazon tells clients to read the body of such a reply, and to retry the request when it holds an error.

This is the kind of bug this lesson is about: a status that hides what happened.

Source: [Amazon Web Services (AWS) Knowledge Center](https://repost.aws/knowledge-center/s3-resolve-200-internalerror), last opened 2026-11-18.

Here the status said success, and only the body held the error. Lesson 02 checks bodies. The status code is the server's summary of what happened. The theory below shows how to check it against the specification.

## Objectives

1. **Write** a REST Assured test that sends a `GET` request through the `systemUnderTest` spec (request specification) and asserts the status code.
2. **Compare** the wrong answers you expected with what the run caught (writing the list down is optional).
3. **Choose** the exact expected status code from the specification row for the case you test.
4. **Diagnose** a red test by reading its failure message against the specification.

## Concepts

| Term | Definition |
|---|---|
| HTTP request | A message to a server: a method (`GET`, `POST`...), a path, headers and an optional body. |
| HTTP response | The server's answer: a status code, headers and an optional body. |
| Status code | A three-digit number that summarizes the outcome: `2xx` success, `3xx` look elsewhere, `4xx` the client asked for something wrong, `5xx` the server failed. |
| REST Assured | A Java library for sending HTTP requests and checking responses in tests. |
| `given / when / then` | REST Assured's three-part chain: set up the request, send it, check the response. |
| Request specification, or spec (`systemUnderTest`) | A reusable bundle of request settings. Kalinka injects one called `systemUnderTest` that already knows the host, port, base path and which planted bug is running. |
| Test oracle | The source of the expected result. Here: the [Shelf API specification](../shelf/shelf-api.md). |
| Planted bug | A bug put into the Shelf on purpose so your test can catch it. Each one runs in its own copy of Shelf, and your test should fail against it. |

## Theory

A test is a question you ask a system. A good question has a wrong answer.

```mermaid
sequenceDiagram
  participant T as Your test
  participant S as Shelf
  T->>S: GET /books/1
  S-->>T: 200 OK, Content-Type: application/json, {"id":1,...}
  Note over T: then(): is 200 what the spec says?
```

REST Assured reads like the sentence you would say out loud. `given()` sets the request up, `when()` sends it, `then()` checks what came back. Every check after `then()` is an **assertion**: if the response disagrees, the test fails with an `AssertionError` that says what was expected and what arrived.

The status code is the first thing to check. It is cheap and always present, and a wrong one usually means something deeper is wrong. But a summary only helps if you check the *right* one. For `GET /books/1`, `200` with the book, `200` with an empty object and `500` are three different behaviors. Only one matches the specification.

Kalinka grades this directly. When you run an exercise, your test runs once against the bug-free Shelf and once against each planted bug. Green on the bug-free Shelf and red on every bug means your test is both correct and sharp. A test that is green against a bug just told you a broken system works.

## Worked example

Open [`FirstRequestExamplesTest`](../src/test/java/academy/restassured/lesson01/FirstRequestExamplesTest.java) and run `existingBookReturns200`.

```java
@Test
@Lesson("rest-assured/01-first-request/example-1")
void existingBookReturns200(RequestSpecification systemUnderTest) {
    given()
        .spec(systemUnderTest)
    .when()
        .get("/books/1")
    .then()
        .statusCode(200);
}
```

Now break it on purpose: change `200` to `201` and run again. Read the failure message. You will see the expected and the actual code side by side. That message is what a colleague reads first when CI goes red. Change it back.

## Bad and good example

Both tests are in the same class. Run both. Kalinka grades them against two planted bugs.

```java
// BAD: it runs, it is green, and it can never fail.
@Test @GradedAgainstBugs @BadExample
@Lesson("rest-assured/01-first-request/bad-and-good-example-1")
void bad_responseIsNotNull(RequestSpecification systemUnderTest) {
    Response response = given().spec(systemUnderTest).when().get("/books/1");
    assertNotNull(response);
}

// GOOD: it states what the specification promises.
@Test @GradedAgainstBugs
@Lesson("rest-assured/01-first-request/bad-and-good-example-1")
void good_okAndJson(RequestSpecification systemUnderTest) {
    given().spec(systemUnderTest)
    .when().get("/books/1")
    .then()
        .statusCode(200)
        .contentType(ContentType.JSON);
}
```

**Why.** REST Assured returns a `Response` object for every answer, including a `500`. So `assertNotNull(response)` is true for every possible server behavior: it is not a check, it is a ritual. The bad test misses both bugs (`500`, and a book sent as plain text). The good test catches both, because it says exactly what a correct answer looks like. Asking "which broken system would still pass this?" is the core skill of this course.

## Common mistakes

**Mistake 1: Asserting on habit.** Copying `.statusCode(200)` into every test, including the "not found" test. The test fails against the bug-free Shelf, and Kalinka reports it as not graded. Your test must pass against the bug-free Shelf before bugs are even tried. Read the specification row for the case you are testing.

**Mistake 2: Bypassing the `systemUnderTest` spec.** Writing `get("http://localhost:8080/shelf/books/1")` with a hard-coded address. It may work on your machine. But it ignores the port Kalinka chose and the planted bug it selected. Then the grader cannot tell your test what it is testing. Always start with `given().spec(systemUnderTest)`.

## Prediction

Name three wrong answers Shelf could give for a book that does not exist, each of which a careless test would accept.

Write your three answers in the comment block at the top of the exercise, before you write any code. A guess made before the run makes the run's answer easier to remember. Nothing reads the block, nothing grades it, and skipping it costs nothing.

## Exercise

Open [`FirstRequestExerciseTest`](../src/test/java/academy/restassured/lesson01/FirstRequestExerciseTest.java). Replace the `// TODO` (to do) line. If you wrote predictions, they go in the block above it first.

**Requirement** (from the [specification](../shelf/shelf-api.md#books)): `GET /books/{id}` for an id that does not exist returns `404`. The seed data has ids 1 to 25, so use `9999`.

**Done when** your test is green on the bug-free Shelf and the run prints `Lesson 01, exercise 1: 4 of 4 bugs caught`. The IDE test tree and the results page show each bug as caught. One of the four bugs is hidden: it has no name and no hint. It is there to measure whether your test checks the rule, not only the bugs it was shown.

**Then compare.** The run names each bug your test caught or let through. Tick the predictions that match one. A bug you caught without predicting it: your test was better than your list. A bug you predicted and missed: your list was better than your test. The hidden bug has no name. You see only caught or escaped.

## Red test

Open [`FirstRequestDiagnosisTest`](../src/test/java/academy/restassured/lesson01/FirstRequestDiagnosisTest.java). Someone else wrote it for the same requirement, and it is red. Run it and read the failure. Why this item: most red tests you read at work were written by someone else.

1. Write one line after `// DIAGNOSIS:`. Say what is wrong and where: in Shelf, in the test, in its data or in its setup. Nothing reads that line.
2. Repair the test and run it again. The run checks your repair against the bugs of the exercise above.

The [specification](../shelf/shelf-api.md#books) decides who is right. The bug-free Shelf follows it by definition. So when a test is red on the bug-free Shelf, the fault is always in the test.

A repair that deletes or loosens a check until the test is green lets a bug through, and the run says so. This item counts for nothing: not for completion and not on the skill card. It is checked only so that you get a true answer.

Solution: [reasoning and code](../solutions/01-first-request.md) (open after you have tried)

## Self-check

Pass standard: all three without looking back.

1. Name one server behavior that `then().statusCode(not(200))` would wrongly accept for the missing-book case.
2. Your test is red against the bug-free Shelf. What does Kalinka show, and why does it not try the bugs?
3. Write, from memory, the `given / when / then` chain that checks `GET /books/2` returns `200` and JSON.

## Takeaways

- Before you run a test, name one broken system it would catch. If you cannot, it is not a test yet.
- Assert the exact status code the specification gives, not "anything but 200".
- Always send requests through the `systemUnderTest` spec.

## Claim

I can write an API test that tells the right answer from a wrong status code.

## Resources

- Real incident: [AWS Knowledge Center, a 200 response that carries an error, for S3 copy requests](https://repost.aws/knowledge-center/s3-resolve-200-internalerror). The organization's own account, last opened 2026-11-18.
- REST Assured usage guide, sections "Static imports" and "Example 1: JSON": [github.com/rest-assured/rest-assured/wiki/Usage](https://github.com/rest-assured/rest-assured/wiki/Usage)
- RFC (Request for Comments) 9110 *HTTP Semantics*, section 15 "Status Codes" (15.3 for 2xx, 15.5.5 for 404 Not Found): [rfc-editor.org/rfc/rfc9110](https://www.rfc-editor.org/rfc/rfc9110)

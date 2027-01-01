---
id: rest-assured/06-updates-deletes-and-isolation
contract: 2
title: Changed too much, too little, or the wrong thing
uses: PATCH and DELETE, data the test creates itself
course: rest-assured
order: 6
prerequisites: [rest-assured/04-creating-resources, rest-assured/05-negative-and-boundary-tests]
time: { study: 0.75, practice: 2.0 }
code: src/test/java/academy/restassured/lesson06
case: { source: "https://community.dropbox.com/en/discussion/comment/203361", checked: 2026-12-13 }
claim: I can test a partial update for what changed and what did not change.
items:
  - { id: rest-assured/06-updates-deletes-and-isolation/real-incident-1, type: real-incident }
  - { id: rest-assured/06-updates-deletes-and-isolation/theory-1, type: theory }
  - { id: rest-assured/06-updates-deletes-and-isolation/example-1, type: example }
  - id: rest-assured/06-updates-deletes-and-isolation/bad-and-good-example-1
    type: bad-and-good-example
    visibleBugs: 2
  - { id: rest-assured/06-updates-deletes-and-isolation/common-mistake-1, type: common-mistake }
  - { id: rest-assured/06-updates-deletes-and-isolation/common-mistake-2, type: common-mistake }
  - { id: rest-assured/06-updates-deletes-and-isolation/prediction-1, type: prediction }
  - id: rest-assured/06-updates-deletes-and-isolation/exercise-1
    type: exercise
    visibleBugs: 4
    hiddenBugs: 1
  - { id: rest-assured/06-updates-deletes-and-isolation/red-test-1, type: red-test, of: rest-assured/06-updates-deletes-and-isolation/exercise-1 }
  - { id: rest-assured/06-updates-deletes-and-isolation/solution-1, type: solution }
  - { id: rest-assured/06-updates-deletes-and-isolation/takeaway-1, type: takeaway }
---

# 06 Changed too much, too little, or the wrong thing

You will use: PATCH and DELETE, data the test creates itself

> [Course](../README.md) · [Shelf API](../shelf/shelf-api.md) · Previous: [05 Wrong at the edge of a rule](05-negative-and-boundary-tests.md) · Next: [07 The wrong person got in](07-authentication-and-authorization.md)

| | |
|---|---|
| **Prerequisites** | [Lesson 04](04-creating-resources.md) (read-after-write), [Lesson 05](05-negative-and-boundary-tests.md) (boundary values: `0` is one) |
| **Why now** | Changing data is where tests start to interfere with each other; the final project changes stock and must stay reliable |
| **Time** | 0.75 h study + 2.0 h practice |
| **Code** | [`src/test/java/academy/restassured/lesson06`](../src/test/java/academy/restassured/lesson06) |

## Real incident

In January 2017, files and folders that some Dropbox users had deleted came back into their accounts: Dropbox had restored them by mistake. On 22 January 2017, Dropbox wrote on its support forum that it had built a fix. The fix would return them to the way they should be: "deleted and out of your Dropbox".

This incident shows the kind of bug this lesson is about: an update or a delete that does not do what its reply says.

Source: [Dropbox Community, a post by a Dropbox employee, 22 January 2017](https://community.dropbox.com/en/discussion/comment/203361), the company's own account, last opened 2026-12-13.

The theory below shows what a test of an update or a delete can check.

## Objectives

1. **Write** a test that proves a `PATCH` changed only the fields it sent, and set each of them to the value sent.
2. **Design** a test that creates its own data, so it passes in any order and on shared environments.
3. **Diagnose** a red test by reading its status code and the request that got it.

## Concepts

| Term | Definition |
|---|---|
| `PUT` | Replace the whole resource with the request body. |
| `PATCH` | Change only the fields present in the request body; absent fields keep their value. |
| `DELETE` | Remove the resource. Success is `204 No Content`. |
| Side effect | A change a request makes beyond its response, such as stored data. |
| Unchanged-field check | Asserting that fields you did not send kept their values. |
| Idempotent | A request that leaves the same state whether it is sent once or many times. |
| Soft delete | Marking a row as deleted instead of removing it. |
| Shared state | Data that several tests read or change, such as seed book 1. |
| Test isolation | Each test creates the data it needs and does not depend on other tests or their order. |

## Theory

You create a book priced 10.00 and send a `PATCH` with only `{"price": 19.50}`. Shelf answers `200` with the book, price 19.50. Is the title still the one you created? The reply shows one, but a reply is a claim. Only a `GET` shows what was stored.

An update test has two halves: what changed, and what did not. Most tests check only the first.

```mermaid
flowchart LR
  A["Arrange: create my own book via the API"] --> B["Act: PATCH {price: 19.50}"]
  B --> C["Assert response: price 19.50"]
  B --> D["Assert stored (GET): price 19.50"]
  B --> E["Assert unchanged: every field you did not send"]
```

`PATCH` promises two things: it touches only the fields you send, and it sets each of them to the value you sent. Check both on the stored book, through a `GET`. A field you did not send is where a `PATCH` that changes too much shows.

The value you send matters too. `0` is a boundary value of the stock rule (lesson 05), so it is the first value to try.

A `PATCH` that sets fields to values is idempotent: the same `PATCH` sent twice leaves the same state as sent once.

A delete test has the same shape: `204` says the server agreed, and only a following `GET` returning `404` shows the book is gone.

**Isolation.** Every graded run here starts from fresh seed data, because Kalinka resets Shelf first. Your CI at work will not. A test that deletes seed book 1 passes alone, then breaks every test that reads book 1, depending on run order. Create the data you change, through the API, inside the test. Read it, change it, delete it: it is yours.

## Worked example

[`UpdateExamplesTest.patchPriceKeepsTitle`](../src/test/java/academy/restassured/lesson06/UpdateExamplesTest.java) creates its own book, patches the price and checks both halves:

```java
String location = createBook(systemUnderTest, NewBook.valid());

given().spec(systemUnderTest).body(Map.of("price", new BigDecimal("19.50")))
.when().patch(location)
.then().statusCode(200);

given().spec(systemUnderTest).config(bigDecimals())
.when().get(location)
.then()
    .statusCode(200)
    .body("price", comparesEqualTo(new BigDecimal("19.50")))
    .body("title", equalTo(NewBook.valid().title()));
```

`createBook` and `bigDecimals()` are helpers in [`Shelf`](../src/test/java/academy/restassured/support/Shelf.java). The first is lesson 04's create, and it returns the `Location`. The second is lesson 02's setting that reads money as `BigDecimal`.

Exercise 1 uses the same rule on two harder values: a zero and a list.

## Bad and good example

```java
// BAD: the server said yes.
given().spec(systemUnderTest).when().delete(location).then().statusCode(204);

// GOOD: the book is gone.
given().spec(systemUnderTest).when().delete(location).then().statusCode(204);
given().spec(systemUnderTest).when().get(location).then().statusCode(404);
```

**Why.** A soft delete that leaves the book readable passes the bad test, and so does a delete that removes the *wrong* book. The good test catches both, because it checks the book you meant to delete.

## Common mistakes

**Mistake 1: Testing on seed data.** `delete("/books/1")` works in Kalinka, which resets Shelf before every graded run. In a real suite it makes tests depend on order: the suite is green when run one way and red another. Create your own book.

**Mistake 2: Sending the whole object in a `PATCH`.** Sending a full `NewBook` with one field changed turns your `PATCH` test into a `PUT` test. Every field is present, so the rule "absent fields keep their value" is never exercised. Send only the field you change, for example `Map.of("stock", 0)`.

## Prediction

You send `PATCH` with only `{"stock": 0}`, and Shelf answers `200`. Name three things that could happen to the stored book that the `200` reply would not show.

Write your three answers in the comment block at the top of the exercise, before you write any code. A guess made before the run makes the run's answer easier to remember. Nothing reads the block, nothing grades it, and skipping it costs nothing.

## Exercise

Open [`UpdateExerciseTest`](../src/test/java/academy/restassured/lesson06/UpdateExerciseTest.java). Replace the `// TODO`. If you wrote predictions, they go in the block above it first.

**Requirement:** a `PATCH` changes only the fields it sends, and sets each of them to the value sent. Create your own book with stock 5 and the tag `keep-me`. Send a `PATCH` with only `{"stock": 0}`. Then send a `PATCH` with only `{"tags": ["keep-me"]}`.

**Done when:** green on the bug-free Shelf, and the run prints `Lesson 06, exercise 1: 5 of 5 bugs caught`. One of the five bugs is hidden: it has no name and no hint. It is there to measure whether your test checks the rule, not only the bugs it was shown.

**Then compare.** The run names each bug your test caught or let through. Tick the predictions that match one. A bug you caught without predicting it: your test was better than your list. A bug you predicted and missed: your list was better than your test. The hidden bug has no name. You see only caught or escaped.

## Red test

Open [`UpdateDiagnosisTest`](../src/test/java/academy/restassured/lesson06/UpdateDiagnosisTest.java). Someone else wrote it for the same requirement, and it is red on the bug-free Shelf. Open it after your own exercise has run. Run it and read the failure. Why this item: most red tests you read at work were written by someone else.

1. Write one line after `// DIAGNOSIS:`. Say what is wrong and where: in Shelf, in the test, in its data or in its setup. Nothing reads that line.
2. Repair the test and run it again. The run checks your repair against the bugs of the exercise above.

A repair that deletes or loosens a check until the test is green lets a bug through, and the run says so. This item counts for nothing: not for completion and not on the skill card. It is checked only so that you get a true answer.

Solution: [reasoning and code](../solutions/06-updates-deletes-and-isolation.md) (open after you have tried)

## Self-check

Pass standard: all three correct.

1. Name a `PATCH` bug that a test checking only the patched field cannot catch.
2. Your suite passes alone and fails when run with a teammate's tests. Name the likely cause and the fix.
3. Why is `0` a better test value for the stock patch than `3`?

## Takeaways

- Assert what changed and what did not.
- Prove deletes with a `GET` that returns `404`.
- Create the data you change, inside the test, through the API.

## Claim

I can test a partial update for what changed and what did not change.

## Resources

- Real incident: [Dropbox Community, 22 January 2017, a post by a Dropbox employee on restored files](https://community.dropbox.com/en/discussion/comment/203361). The company's own account, last opened 2026-12-13.
- RFC 5789 *PATCH Method for HTTP*, section 2: [rfc-editor.org/rfc/rfc5789](https://www.rfc-editor.org/rfc/rfc5789)
- RFC 9110, section 9.3.4 "PUT" and section 9.3.5 "DELETE": [rfc-editor.org/rfc/rfc9110](https://www.rfc-editor.org/rfc/rfc9110)

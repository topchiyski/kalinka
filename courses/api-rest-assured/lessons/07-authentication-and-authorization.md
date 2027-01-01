---
id: rest-assured/07-authentication-and-authorization
contract: 2
title: The wrong person got in
uses: tokens, 401 and 403, an authorization matrix
course: rest-assured
order: 7
prerequisites: [rest-assured/05-negative-and-boundary-tests, rest-assured/06-updates-deletes-and-isolation]
time: { study: 0.75, practice: 2.0 }
code: src/test/java/academy/restassured/lesson07
case: { source: "https://www.pentestpartners.com/security-blog/tour-de-peloton-exposed-user-data/", checked: 2026-12-03 }
claim: I can turn an access rule into a matrix of callers and status codes, and tell "not signed in" from "not allowed".
items:
  - { id: rest-assured/07-authentication-and-authorization/real-incident-1, type: real-incident }
  - { id: rest-assured/07-authentication-and-authorization/theory-1, type: theory }
  - { id: rest-assured/07-authentication-and-authorization/example-1, type: example }
  - id: rest-assured/07-authentication-and-authorization/bad-and-good-example-1
    type: bad-and-good-example
    visibleBugs: 2
  - { id: rest-assured/07-authentication-and-authorization/common-mistake-1, type: common-mistake }
  - { id: rest-assured/07-authentication-and-authorization/common-mistake-2, type: common-mistake }
  - { id: rest-assured/07-authentication-and-authorization/prediction-1, type: prediction }
  - id: rest-assured/07-authentication-and-authorization/exercise-1
    type: exercise
    visibleBugs: 3
    hiddenBugs: 1
  - { id: rest-assured/07-authentication-and-authorization/red-test-1, type: red-test, of: rest-assured/07-authentication-and-authorization/exercise-1 }
  - { id: rest-assured/07-authentication-and-authorization/solution-1, type: solution }
  - { id: rest-assured/07-authentication-and-authorization/takeaway-1, type: takeaway }
---

# 07 The wrong person got in

You will use: tokens, 401 and 403, an authorization matrix

> [Course](../README.md) · [Shelf API](../shelf/shelf-api.md) · Previous: [06 Changed too much, too little, or the wrong thing](06-updates-deletes-and-isolation.md) · Next: [08 The contract that drifted, and the final project](08-maintainable-suites-and-final-project.md)

| | |
|---|---|
| **Prerequisites** | [Lesson 05](05-negative-and-boundary-tests.md) (parameterized tables of test cases), [Lesson 06](06-updates-deletes-and-isolation.md) (creating your own data) |
| **Why now** | Until now the `systemUnderTest` spec signed you in as admin; from here on your tests choose who is calling |
| **Time** | 0.75 h study + 2.0 h practice |
| **Code** | [`src/test/java/academy/restassured/lesson07`](../src/test/java/academy/restassured/lesson07) |

## Real incident

In 2021, a security researcher found that a Peloton API returned private account data to callers who were not signed in. The first fix let only signed-in members call it. Any member could still read any other member's data.

This incident shows the kind of bug this lesson is about: a caller who is let in without the right to be.

Source: [Pen Test Partners](https://www.pentestpartners.com/security-blog/tour-de-peloton-exposed-user-data/), a researcher's report, last opened 2026-12-03.

The theory below shows how to list every caller and the answer each one should get. Who owns the data is a separate check, not part of this lesson.

## Objectives

1. **Write** a test that obtains a bearer token and sends it with a request.
2. **Choose** `401 Unauthorized` or `403 Forbidden` for each caller from the specification, and assert the exact code.
3. **Design** an authorization matrix for an endpoint (who × expected outcome) and implement it as a parameterized test.
4. **Diagnose** a red test by reading its status code and the request that got it.

## Concepts

| Term | Definition |
|---|---|
| Authentication | Proving who you are, here by signing in and receiving a token. |
| Authorization | Deciding what an authenticated user may do, here by role. |
| Bearer token | A string that proves a sign-in; whoever holds it is treated as that user. Sent as `Authorization: Bearer <token>`. |
| Role | A named set of permissions: `READER` or `ADMIN` in Shelf. |
| `401 Unauthorized` | "I do not know who you are": no token, a header without `Bearer `, an expired token, or a token the service did not issue. The name is historical; it means unauthenticated. |
| `403 Forbidden` | "I know who you are, and you may not do this." |
| Authorization matrix | A table of callers (anonymous, invalid token, each role) against expected results for one endpoint. |
| `@Anonymous` | Parameter annotation that gives you the `systemUnderTest` spec without any token. |

## Theory

Confession first: the `systemUnderTest` spec has been sending `Authorization: Bearer <admin token>` with every request. That is why your `POST /books` calls worked. From now on you ask for `@Anonymous RequestSpecification anonymous` and sign in yourself.

```mermaid
sequenceDiagram
  participant T as Your test
  participant S as Shelf
  T->>S: POST /auth/token {reader, reader-pass}
  S-->>T: 200 {token, role: READER}
  T->>S: DELETE /books/26, Authorization: Bearer token
  S-->>T: 403 FORBIDDEN
```

Security bugs are rarely in the happy path. "Admin can delete" works in every demo. The bugs are in the other rows: the reader who can delete, the request with no token that goes through, the forged token that passes. So security testing starts with the **authorization matrix**. List every kind of caller and the outcome the specification promises.

| Caller | `DELETE /books/{id}` |
|---|---|
| no token | 401 |
| token the service never issued | 401 |
| `READER` | 403 |
| `ADMIN` | 204 |

The two error codes mean different things, and clients act on them differently. A `401` sends you to the sign-in page; a `403` tells you to stop asking. A service that mixes them up breaks clients even when it blocks the right people. Assert the exact code.

A matrix is a table of test cases, so lesson 05's tool fits: one parameterized test, one row per caller.

## Worked example

Any signed-in user may list their own orders ([specification](../shelf/shelf-api.md#orders)). Here a reader signs in and does that.

[`AuthExamplesTest.readerSignsInAndListsOwnOrders`](../src/test/java/academy/restassured/lesson07/AuthExamplesTest.java):

```java
String token =
    given().spec(anonymous).body(Map.of("username", "reader", "password", "reader-pass"))
    .when().post("/auth/token")
    .then().statusCode(200).body("role", equalTo("READER"))
    .extract().path("token");

given().spec(anonymous).header("Authorization", "Bearer " + token)
.when().get("/orders")
.then().statusCode(200);
```

REST Assured also offers `auth().oauth2(token)`, which sends the same header. The explicit header is used here so you can see exactly what goes over the wire. The helper `Shelf.tokenFor(anonymous, "reader")` wraps the sign-in. Use it from here on, this exercise included.

## Bad and good example

```java
// BAD: the admin can delete. Of course the admin can delete.
given().spec(anonymous).header("Authorization", "Bearer " + adminToken)
    .when().delete(location).then().statusCode(204);

// GOOD: the people who must not, cannot.
given().spec(anonymous).when().delete(location).then().statusCode(401);
given().spec(anonymous).header("Authorization", "Bearer " + readerToken)
    .when().delete(location).then().statusCode(403);
given().spec(anonymous).header("Authorization", "Bearer " + adminToken)
    .when().delete(location).then().statusCode(204);
```

**Why.** A service with no role check, or no authentication check at all, passes the bad test: the admin is allowed in either way. The good test asks the questions an attacker would ask. Note the order: the forbidden calls go first, so the book still exists when they run, and a `404` cannot hide a missing check.

## Common mistakes

**Mistake 1: Treating 401 and 403 as the same.** `statusCode(anyOf(is(401), is(403)))` blocks the right people and still lets a client-breaking bug through. Use the matrix: each row has one code.

**Mistake 2: Testing authorization on one endpoint and assuming the rest.** Role checks are written per endpoint, often by different people. `POST`, `PUT`, `PATCH` and `DELETE` each need their own matrix. In a real suite, generate the rows from one table per endpoint.

## Prediction

Think of the authorization matrix for creating a book. Think of every kind of caller who could send this request. Name three ways Shelf could let the wrong one in, or turn one away with the wrong answer.

Write your three answers in the comment block at the top of the exercise, before you write any code. A guess made before the run makes the run's answer easier to remember. Nothing reads the block, nothing grades it, and skipping it costs nothing.

## Exercise

Open [`AuthExerciseTest`](../src/test/java/academy/restassured/lesson07/AuthExerciseTest.java). Replace the `// TODO`. If you wrote predictions, they go in the block above it first.

**Requirement:** only an `ADMIN` may create a book. Every other caller gets the status and `error` value the [specification](../shelf/shelf-api.md#authentication) gives. Send `POST /books` with a valid book, once for each kind of caller.

**Done when:** green on the bug-free Shelf, and the run prints `Lesson 07, exercise 1: 4 of 4 bugs caught`. One of the four bugs is hidden: it has no name and no hint. It is there so that the count includes a bug you were not shown.

**Then compare.** The run names each bug your test caught or let through. Tick the predictions that match one. A bug you caught without predicting it: your test was better than your list. A bug you predicted and missed: your list was better than your test. The hidden bug has no name. You see only caught or escaped.

## Red test

Open [`AuthDiagnosisTest`](../src/test/java/academy/restassured/lesson07/AuthDiagnosisTest.java). Someone else wrote it for the same requirement, and it is red on the bug-free Shelf. Open it after your exercise is done. Run it and read the failure. Why this item: most red tests you read at work were written by someone else.

1. Write one line after `// DIAGNOSIS:`. Say what is wrong and where: in Shelf, in the test, in its data or in its setup. Nothing reads that line.
2. Repair the test and run it again. The run checks your repair against the bugs of the exercise above.

A repair that deletes or loosens a check until the test is green lets a bug through, and the run says so. This item counts for nothing: not for completion and not on the skill card. It is checked only so that you get a true answer.

Solution: [reasoning and code](../solutions/07-authentication-and-authorization.md) (open after you have tried)

## Self-check

Pass standard: all three correct.

1. Which code for: no token; an expired token; a reader editing a book; an admin editing a book that does not exist?
2. Why do the forbidden calls in the good delete test run before the allowed one?
3. Write the authorization matrix for `PUT /books/{id}` on a book that exists.

## Takeaways

- Write the authorization matrix before the tests; every row is one test case.
- Assert the exact code: `401` means "who are you?", `403` means "you may not".
- Run forbidden calls first, while the target still exists.

## Claim

I can turn an access rule into a matrix of callers and status codes, and tell "not signed in" from "not allowed".

## Resources

- Real incident: [Pen Test Partners, 5 May 2021, "Tour de Peloton: Exposed user data"](https://www.pentestpartners.com/security-blog/tour-de-peloton-exposed-user-data/). A researcher's report, last opened 2026-12-03.
- RFC 9110, section 15.5.2 "401 Unauthorized" and section 15.5.4 "403 Forbidden": [rfc-editor.org/rfc/rfc9110](https://www.rfc-editor.org/rfc/rfc9110)
- RFC 6750 *Bearer Token Usage*, section 2.1 "Authorization Request Header Field": [rfc-editor.org/rfc/rfc6750](https://www.rfc-editor.org/rfc/rfc6750)
- OWASP (Open Worldwide Application Security Project) API Security Top 10 (2023), API1 "Broken Object Level Authorization" and API5 "Broken Function Level Authorization": [owasp.org/API-Security](https://owasp.org/API-Security/)

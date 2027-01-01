# Solution: authorization matrix for creating books

> [Course](../README.md) · [Lesson 07](../lessons/07-authentication-and-authorization.md) · [Code](../src/solutions/java/academy/restassured/lesson07/AuthSolutionTest.java)

Try the exercise before reading this. The reasoning matters more than the code.

## Reference predictions

The question was: how could Shelf let the wrong caller create a book, or turn one away with the wrong answer? These are the conditions worth testing. Some of them have a planted bug in this lesson, and some do not.

- A reader is let in where `403` belongs.
- A request with no token gets `403` instead of `401`.
- A forged token is accepted, or refused with `403`.
- An expired token is still accepted.
- A refusal has the right status and the wrong `error`.
- A refused request still stores the book.
- The admin is refused.

A list that only matched the bugs of this lesson would be a guess at the catalog. Testing is about the rule, so list what the rule rules out.

## Reasoning path

1. **List every kind of caller, not every user.** For authentication: no token, a forged token. The specification also gives `401` to a header without `Bearer ` and to an expired token. The first goes through the same check as no token. The second takes an hour to appear, too long for a test run. For authorization: one row per role. Two readers would add nothing here, because the rule is about roles.
2. **One expected outcome per row,** straight from the [specification](../shelf/shelf-api.md#authentication): status and `error`.
3. **Forge the token as a stranger would.** `not-a-real-token` is well formed as a header and meaningless to the service. That is exactly what a broken token check must reject.
4. **Same request in every row.** Only the `Authorization` header differs, so a failure points at the auth check and nothing else.

## Code

```java
@ParameterizedTest(name = "{0} -> {1}")
@CsvSource({
        "anonymous,     401, UNAUTHENTICATED",
        "invalid-token, 401, UNAUTHENTICATED",
        "reader,        403, FORBIDDEN",
        "admin,         201,"
})
void onlyAnAdminMayCreateABook(String caller, int expectedStatus, String expectedError,
                               @Anonymous RequestSpecification anonymous) {
    RequestSpecification request = given().spec(anonymous).body(NewBook.valid());
    switch (caller) {
        case "anonymous" -> { }
        case "invalid-token" -> request.header("Authorization", "Bearer not-a-real-token");
        default -> request.header("Authorization", "Bearer " + tokenFor(anonymous, caller));
    }
    request.when().post("/books")
           .then().statusCode(expectedStatus).body("error", equalTo(expectedError));
}
```

The empty last column on the admin row arrives as `null`, and a created book has no `error` field, so `equalTo(null)` holds.

## What each bug teaches

| Planted bug | A weaker test that misses it | Lesson |
|---|---|---|
| `lesson-07-reader-can-create` | Testing anonymous and admin only | Authorization bugs hide between "nobody" and "everybody". |
| `lesson-07-anonymous-gets-403` | `anyOf(is(401), is(403))` | Clients branch on the code. The wrong one breaks sign-in flows. |
| `lesson-07-invalid-token-gets-403` | Never sending a forged token | "Has a token" and "has a valid token" are different checks, and one can be missing. |

## The red test

The red test is the same matrix for `POST /books`, one row per caller. On the bug-free Shelf it fails on the reader row:

```text
1 expectation failed.
Expected status code <403> but was <401>.
```

**Diagnosis.** `// DIAGNOSIS: the request is wrong. The reader row sends its token without "Bearer " before it, and the specification answers 401 to that.` Shelf is right to refuse it. When the product says no, check what you sent.

**Reference repair.** The reader row sends its token as every other signed-in row does:

```java
default -> request.header("Authorization", "Bearer " + tokenFor(anonymous, caller));
```

Changing the reader row to expect `401` also goes green on the bug-free Shelf. Then the row tests the broken header, not the rule, and a reader who can create books gets through. The run reports that bug as escaped.

Code: [`AuthDiagnosisSolutionTest`](../src/solutions/java/academy/restassured/lesson07/AuthDiagnosisSolutionTest.java)

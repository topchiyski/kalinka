# Solution: title length rule

> [Course](../README.md) · [Lesson 05](../lessons/05-negative-and-boundary-tests.md) · [Code](../src/solutions/java/academy/restassured/lesson05/BoundarySolutionTest.java)

Try the exercise before reading this. The reasoning matters more than the code.

## Reference predictions

The question was: where did a developer most likely get the title rule wrong? These are the conditions worth testing. Some of them have a planted bug in this lesson, and some do not.

- An empty title is accepted.
- A title of exactly 120 characters is rejected.
- A title of 121 characters is accepted.
- A title with a tab or a line break around it is not trimmed.
- A title of 120 letters such as `é` is rejected, because bytes were counted instead of characters.
- A title with no `title` field at all is accepted.
- A rejected title gets the right status, and the error names another field or none.

A list that only matched the bugs of this lesson would be a guess at the catalog. Testing is about the rule, so list what the rule rules out.

## Reasoning path

1. **Partitions from the rule.** "1 to 120 characters after trimming; whitespace only is invalid" gives four groups: too short (empty), valid, too long, and whitespace only. Whitespace only is its own group because its raw length is valid but its trimmed length is not.
2. **Boundaries of the valid group.** Two-value BVA on each edge: `""` and `"A"` at the bottom, 120 and 121 characters at the top.
3. **One value for the whitespace group.** `"   "`.
4. **Prove the reason.** For each rejection, `fields.field` must contain `title`. That stops the test from passing because some other field happened to be invalid.

| Case | Title | Expected |
|---|---|---|
| below min | `""` | 400, names `title` |
| min | `"A"` | 201 |
| max | 120 × `A` | 201 |
| above max | 121 × `A` | 400, names `title` |
| whitespace only | `"   "` | 400, names `title` |

## Code

```java
static Stream<Arguments> titles() {
    return Stream.of(
            arguments("empty (below min)", "", 400, hasItem("title")),
            arguments("1 char (min)", "A", 201, nullValue()),
            arguments("120 chars (max)", "A".repeat(120), 201, nullValue()),
            arguments("121 chars (above max)", "A".repeat(121), 400, hasItem("title")),
            arguments("spaces only", "   ", 400, hasItem("title")));
}

@ParameterizedTest(name = "{0} -> {2}")
@MethodSource("titles")
void titleLengthRule(String label, String title, int expectedStatus, Matcher<?> errorFields,
                     RequestSpecification systemUnderTest) {
    given().spec(systemUnderTest).body(NewBook.valid().withTitle(title))
    .when().post("/books")
    .then().statusCode(expectedStatus).body("fields.field", errorFields);
}
```

Passing the matcher in as data keeps the test free of `if` statements: every row is checked the same way.

## What each bug teaches

| Planted bug | A weaker test that misses it | Lesson |
|---|---|---|
| `lesson-05-title-max-off-by-one` | Testing 120 and 200 characters | The first invalid value is 121. 200 is rejected by the bug too. |
| `lesson-05-title-empty-accepted` | Testing only long titles | Every range has two ends. |
| `lesson-05-title-max-exclusive` | Testing 119 and 121 | The boundary value itself is the one that tells `<` from `<=`. |

## The red test

The red test is a table of five titles. On the bug-free Shelf one row fails, "120 characters wrapped in spaces -> 400":

```text
1 expectation failed.
Expected status code <400> but was <201>.
```

**Diagnosis.** `// DIAGNOSIS: the test data is wrong. The rule counts the title after trimming spaces, so 120 letters wrapped in spaces is a valid title.` Shelf follows the specification. The test reads the edge as raw length and misses the words "after trimming".

**Reference repair.** The row expects `201` and no error fields:

```java
arguments("120 characters wrapped in spaces", " " + "A".repeat(120) + " ", 201, nullValue()),
```

Deleting the row also makes the test green. But then `lesson-05-title-max-exclusive` escapes: no other row sends a valid title of 120 characters. A wrong expectation is a bug in the test. Fix the expectation, and keep the value that sits on the edge.

Code: [`BoundaryDiagnosisSolutionTest`](../src/solutions/java/academy/restassured/lesson05/BoundaryDiagnosisSolutionTest.java)

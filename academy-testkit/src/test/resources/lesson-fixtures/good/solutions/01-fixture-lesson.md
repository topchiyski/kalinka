# Solution: unknown id returns 404

> [Lesson 01](../lessons/01-fixture-lesson.md)

## Reasoning path

1. **Find the oracle.** The rule says an unknown id returns 404.
2. **Pick the assertion.** Only the exact code rejects every wrong answer.

## Code

```java
given().spec(systemUnderTest).when().get("/books/9999").then().statusCode(404);
```

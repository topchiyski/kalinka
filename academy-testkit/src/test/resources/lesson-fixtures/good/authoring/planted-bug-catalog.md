# Planted-bug catalog: course `fixture`

A fixture catalog for the lesson linter.

## Catalog

### Lesson 01: a fixture lesson

| Bug ID | Item | Category | What the bug does | Where it comes from | Hint shown on escape | Hidden |
|---|---|---|---|---|---|---|
| `fixture-01-bad-and-good-example-500` | `fixture/01-fixture-lesson/bad-and-good-example-1` | status code | Answers 500 | An exception nothing catches | The service answered 500. | no |
| `fixture-01-bad-and-good-example-text` | `fixture/01-fixture-lesson/bad-and-good-example-1` | content type | Answers plain text | A handler that returns a string | The body was plain text. | no |
| `fixture-01-missing-200` | `fixture/01-fixture-lesson/exercise-1` | status code | Unknown id returns 200 | The lookup result is not checked | 200 for a book that does not exist. | no |
| `fixture-01-missing-500` | `fixture/01-fixture-lesson/exercise-1` | status code | Unknown id returns 500 | An empty result is read without a check | An unknown id crashed the service. | no |
| `fixture-01-missing-204` | `fixture/01-fixture-lesson/exercise-1` | status code | Unknown id returns 204 | A null result becomes 204 | 204 is a success. | no |
| `fixture-01-hidden-bug-1` | `fixture/01-fixture-lesson/exercise-1` | status code | Unknown id returns 400 | One handler answers every failure as a bad request | (none) | yes |

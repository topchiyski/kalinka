# Planted-bug catalog: course `rest-assured`

> [Course](../README.md) · [Shelf API](../shelf/shelf-api.md) · **Planted-bug catalog** · [Content test spec](../../../docs/testing/test-design/content-and-lessons.md)

*Version 1.0.0 · last reviewed 2026-12-01 · audience: lesson authors and reviewers*

Every planted bug in the course, in one place. This page is the authored specification; the bug registry in `academy-shelf` implements it, and `BugCatalogConsistencyTest` fails if the two disagree (ENGINE-REQUIREMENT-8, [FUNCTIONAL-REQUIREMENT-18 in the technical design](../../../docs/design/technical-design.md#3-requirements)).

**Learners:** reading this page before you finish an exercise spoils it. The repository is open source, so nothing here is secret, and grading relies on that being acceptable: a hidden bug measures whether you test the rule, not whether you have memorized a list.

## Rules for every planted bug

1. **One change per planted bug.** A planted bug changes one behavior of the [Shelf API](../shelf/shelf-api.md). Everything else stays correct.
2. **Caught by an assertion.** The reference solution catches it with an assertion failure, never with a crash ([GRADER-RULE-2](../../../docs/testing/test-design/grading-engine.md#grading-rules), proof [TEST-CONDITION-CONTENT-08](../../../docs/testing/test-design/content-and-lessons.md#planted-bug-proofs)).
3. **Hints name the symptom, not the fix.** A hint says what the service did wrong. It never contains the assertion that would catch it. Hidden bugs show no hint at all (GRADER-RULE-5).
4. **Bad and good examples are graded too.** The bad half of each example must miss at least one planted bug listed for it, and the good half must catch all of them ([TEST-CONDITION-CONTENT-06](../../../docs/testing/test-design/content-and-lessons.md#planted-bug-proofs)).
5. **Realistic bugs only.** Every planted bug records the human mistake that produces it. A planted bug with no honest origin is replaced.
6. **Hidden bugs are not named.** A hidden bug has an ID that describes nothing (`lesson-03-hidden-bug-1`). Its row on this page is the only place that says what it does.
7. **No two planted bugs are the same bug.** Two planted bugs never change the same behavior of the same endpoint.

## Catalog

Columns: **Bug ID** · **Item** it grades · **Category** · **What the bug does** · **Where it comes from** · **Hint shown on escape** · **Hidden** (graded, no hint).

### Lesson 01: first request and the status-code oracle

| Bug ID | Item | Category | What the bug does | Where it comes from | Hint shown on escape | Hidden |
|---|---|---|---|---|---|---|
| `lesson-01-book-get-500` | `rest-assured/01-first-request/bad-and-good-example-1` | status code | `GET /books/1` answers `500` with an error body | An exception on the read path that nothing catches: one record trips a null or a conversion while it is turned into JSON | Your test passed while the service answered 500. A response object always exists, so check what it says. | no |
| `lesson-01-book-get-text-plain` | `rest-assured/01-first-request/bad-and-good-example-1` | content type | `GET /books/1` returns the book as `text/plain` | The handler returns a ready-made string, and the framework labels a string as plain text | The body came back as plain text, not JSON. | no |
| `lesson-01-missing-200-empty` | `rest-assured/01-first-request/exercise-1` | status code | Unknown id returns `200` with `{}` | The lookup finds nothing and the handler answers with an empty object instead of an error | The service said 200 OK for a book that does not exist. | no |
| `lesson-01-missing-500` | `rest-assured/01-first-request/exercise-1` | status code | Unknown id returns `500` | The code takes the value out of an empty result without checking, and no handler turns that into 404 | An unknown id crashed the service. "Not 200" is not the same as "the right error". | no |
| `lesson-01-missing-204` | `rest-assured/01-first-request/exercise-1` | status code | Unknown id returns `204` and no body | The handler returns null for "not found", and the framework turns null into 204 | 204 means success with no content. A missing book is not a success. | no |
| `lesson-01-hidden-bug-1` | `rest-assured/01-first-request/exercise-1` | status code | Unknown id returns `400 INVALID_ID` | One catch-all handler answers every lookup failure as a bad request | (none) | yes |

### Lesson 02: response bodies

| Bug ID | Item | Category | What the bug does | Where it comes from | Hint shown on escape | Hidden |
|---|---|---|---|---|---|---|
| `lesson-02-bad-and-good-example-wrong-title` | `rest-assured/02-response-bodies/bad-and-good-example-1` | wrong value | Book 3 is returned with book 4's title | A field is looked up by list position instead of by id, so it comes from the next row: ids start at 1, positions at 0 | A field was present but held the wrong value. | no |
| `lesson-02-bad-and-good-example-author-empty` | `rest-assured/02-response-bodies/bad-and-good-example-1` | wrong value | Book 3 has `"author": ""` | A missing value is turned into an empty string on the way out, by a default in the mapper or in the column | An empty string is not null. | no |
| `lesson-02-isbn-dropped` | `rest-assured/02-response-bodies/exercise-1` | missing field | `isbn` is missing from the response | The field was renamed or hidden in the response class, or nulls are left out of the JSON and this one is null | A field disappeared from the response and your test did not notice. | no |
| `lesson-02-stock-as-string` | `rest-assured/02-response-bodies/exercise-1` | type change | `stock` is returned as the string `"7"` | A number is written as text, by a serializer setting or after a trip through a string | `stock` arrived as a string. The type is part of the contract. | no |
| `lesson-02-author-from-other-book` | `rest-assured/02-response-bodies/exercise-1` | wrong value | `author` is `"Ana Dimitrova"` | A field is looked up by list position instead of by id, so the author comes from the next row | The author belongs to a different book. | no |
| `lesson-02-hidden-bug-1` | `rest-assured/02-response-bodies/exercise-1` | wrong value | `title` has a trailing space | Text stored in a fixed-width column, or imported without trimming | (none) | yes |

### Lesson 03: collections, query parameters and pagination

| Bug ID | Item | Category | What the bug does | Where it comes from | Hint shown on escape | Hidden |
|---|---|---|---|---|---|---|
| `lesson-03-bad-and-good-example-filter-ignored` | `rest-assured/03-collections-and-pagination/bad-and-good-example-1` | collection | `author` filter is ignored; the first unfiltered page comes back | The code reads the filter under another name, and an unknown parameter is ignored without an error | The list was not empty, but it was not filtered either. | no |
| `lesson-03-bad-and-good-example-filter-drops-last-match` | `rest-assured/03-collections-and-pagination/bad-and-good-example-1` | collection | Filter returns 3 of the 4 matching books, `total` 3 | A loop bound stops one short of the last element | One matching book went missing. | no |
| `lesson-03-page-off-by-one` | `rest-assured/03-collections-and-pagination/exercise-1` | pagination | Offset is one too small: page 4, size 7 returns ids 21 to 25 | The row range includes its lower bound, so the page starts on the last row of the page before | The page started one item too early. | no |
| `lesson-03-last-page-dropped` | `rest-assured/03-collections-and-pagination/exercise-1` | pagination | The page count is computed with whole-number division, so a last page that is not full does not exist: `totalPages` is 3 and page 4 comes back empty | The page count is computed with whole-number division, so a last page that is not full does not exist | The last books of the list are on no page. | no |
| `lesson-03-total-is-page-count` | `rest-assured/03-collections-and-pagination/exercise-1` | pagination | `total` reports the items on this page, not in the catalog | `total` is taken from the size of the page list instead of a count of the collection | A count field described the page, not the whole collection. | no |
| `lesson-03-hidden-bug-1` | `rest-assured/03-collections-and-pagination/exercise-1` | pagination | `size` is ignored and 10 is always used | The code reads the size under another name, so the default always applies | (none) | yes |

### Lesson 04: creating resources

| Bug ID | Item | Category | What the bug does | Where it comes from | Hint shown on escape | Hidden |
|---|---|---|---|---|---|---|
| `lesson-04-bad-and-good-example-not-persisted` | `rest-assured/04-creating-resources/bad-and-good-example-1` | persistence | `POST` returns `201` and an echo, but nothing is stored | A missing commit, or a save that fails after the reply was built | The service said "created" and then could not find the book. | no |
| `lesson-04-bad-and-good-example-tags-dropped` | `rest-assured/04-creating-resources/bad-and-good-example-1` | persistence | Tags are echoed in the `201` body but stored as `[]` | A field that the storage mapping never knew about | Part of what you sent was not stored. | no |
| `lesson-04-location-wrong-id` | `rest-assured/04-creating-resources/exercise-1` | header | `Location` points to the previous id | The address is built from a counter or a collection size that was read before the insert | The `Location` header pointed at a different book. | no |
| `lesson-04-title-truncated` | `rest-assured/04-creating-resources/exercise-1` | persistence | The stored title is cut to 20 characters. The reply still shows it whole | The stored column is shorter than the rule allows, and the database cuts the text without an error | A long title came back shorter. | no |
| `lesson-04-price-rounded` | `rest-assured/04-creating-resources/exercise-1` | wrong value | Price is rounded to a whole number when stored | The stored type holds whole numbers, or the value passes through an integer conversion | A price changed between what you sent and what was stored. | no |
| `lesson-04-hidden-bug-1` | `rest-assured/04-creating-resources/exercise-1` | status code | Create returns `200` instead of `201` | The framework's default success status was never changed for a create | (none) | yes |

### Lesson 05: negative and boundary tests

| Bug ID | Item | Category | What the bug does | Where it comes from | Hint shown on escape | Hidden |
|---|---|---|---|---|---|---|
| `lesson-05-bad-and-good-example-price-zero-accepted` | `rest-assured/05-negative-and-boundary-tests/bad-and-good-example-1` | validation boundary | Price check is `>= 0`, so `0.00` is accepted | "More than zero" was written as "not negative" | A value just outside the valid range was accepted. | no |
| `lesson-05-bad-and-good-example-price-max-exclusive` | `rest-assured/05-negative-and-boundary-tests/bad-and-good-example-1` | validation boundary | Price check is `< 9999.99`, so the maximum is rejected | An upper limit written as "less than" where the rule says "up to" | A value at the edge of the valid range was rejected. | no |
| `lesson-05-title-max-off-by-one` | `rest-assured/05-negative-and-boundary-tests/exercise-1` | validation boundary | A 121-character title is accepted | The limit in the code is one more than the limit in the rule | One character too many got through. | no |
| `lesson-05-title-empty-accepted` | `rest-assured/05-negative-and-boundary-tests/exercise-1` | validation boundary | An empty title is accepted | "Required" was checked as "not null" only | The shortest invalid title got through. | no |
| `lesson-05-title-max-exclusive` | `rest-assured/05-negative-and-boundary-tests/exercise-1` | validation boundary | A 120-character title is rejected | "Up to 120" written as "less than 120" | The longest valid title was rejected. | no |
| `lesson-05-hidden-bug-1` | `rest-assured/05-negative-and-boundary-tests/exercise-1` | validation boundary | A title of only spaces is accepted | The length is checked before the spaces are trimmed | (none) | yes |

### Lesson 06: updates, deletes and test isolation

| Bug ID | Item | Category | What the bug does | Where it comes from | Hint shown on escape | Hidden |
|---|---|---|---|---|---|---|
| `lesson-06-bad-and-good-example-soft-delete` | `rest-assured/06-updates-deletes-and-isolation/bad-and-good-example-1` | state | `DELETE` returns `204` but the book can still be read | The row is only marked as deleted, and the read path forgets the mark | "Deleted" did not mean gone. | no |
| `lesson-06-bad-and-good-example-delete-wrong-id` | `rest-assured/06-updates-deletes-and-isolation/bad-and-good-example-1` | state | `DELETE` removes the book with the previous id | Removal by list position instead of by id, so a neighbor goes | Something was deleted. Was it the right thing? | no |
| `lesson-06-patch-as-put` | `rest-assured/06-updates-deletes-and-isolation/exercise-1` | partial update | Fields absent from the `PATCH` body are reset (`title` becomes `null`) | The handler builds a whole new object from the request and saves it over the old one | Fields you did not send were changed. | no |
| `lesson-06-patch-not-saved` | `rest-assured/06-updates-deletes-and-isolation/exercise-1` | persistence | Response shows the new value, stored book keeps the old one | The reply is built from the request, and the save is missing or rolled back | The response and the stored data disagree. | no |
| `lesson-06-patch-ignores-zero` | `rest-assured/06-updates-deletes-and-isolation/exercise-1` | partial update | `stock: 0` is treated as "absent" and ignored | "Was this field sent?" is tested as "is it not zero?" | A zero was treated as "no value". | no |
| `lesson-06-patch-tags-appended` | `rest-assured/06-updates-deletes-and-isolation/exercise-1` | partial update | A `PATCH` that sends `tags` adds them to the stored tags instead of replacing them, so the same `PATCH` twice adds them twice | The handler merges the sent list into the stored one, by `addAll` or by a JSON merge setting that appends to collections | The tags you sent were added to the ones the book had. | no |
| `lesson-06-hidden-bug-1` | `rest-assured/06-updates-deletes-and-isolation/exercise-1` | partial update | `PATCH` empties `tags` | A list that was not sent is read as an empty list | (none) | yes |

### Lesson 07: authentication and authorization

| Bug ID | Item | Category | What the bug does | Where it comes from | Hint shown on escape | Hidden |
|---|---|---|---|---|---|---|
| `lesson-07-bad-and-good-example-reader-can-delete` | `rest-assured/07-authentication-and-authorization/bad-and-good-example-1` | authorization | A `READER` can delete books | The role check is missing on one operation | A user without the right role was allowed in. | no |
| `lesson-07-bad-and-good-example-anonymous-can-delete` | `rest-assured/07-authentication-and-authorization/bad-and-good-example-1` | authorization | Deleting needs no token at all | One route was left out of the sign-in check | Nobody checked who was asking. | no |
| `lesson-07-reader-can-create` | `rest-assured/07-authentication-and-authorization/exercise-1` | authorization | A `READER` can create books | The role check is missing on one operation | A user without the right role was allowed in. | no |
| `lesson-07-anonymous-gets-403` | `rest-assured/07-authentication-and-authorization/exercise-1` | status code | No token returns `403` instead of `401` | The security layer has one refusal for every case and answers 403 where 401 belongs | "Who are you?" and "you may not" are different answers. | no |
| `lesson-07-invalid-token-gets-403` | `rest-assured/07-authentication-and-authorization/exercise-1` | authentication | A token the service never issued is treated as a valid `READER` | The token is read and never verified, and an unknown caller falls back to the lowest role | A made-up token was accepted as a real one. | no |
| `lesson-07-hidden-bug-1` | `rest-assured/07-authentication-and-authorization/exercise-1` | authorization | Creating needs no token | One route was left out of the sign-in check | (none) | yes |

### Lesson 08: maintainable suites, schemas and the final project

| Bug ID | Item | Category | What the bug does | Where it comes from | Hint shown on escape | Hidden |
|---|---|---|---|---|---|---|
| `lesson-08-bad-and-good-example-price-as-string` | `rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1` | schema | Book 1's `price` is the string `"24.50"` | Money written as text by a serializer setting | A field changed type. | no |
| `lesson-08-bad-and-good-example-id-missing` | `rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1` | schema | Book 1 has no `id` field | The field was hidden or renamed in the response class | A required field was missing. | no |
| `lesson-08-total-as-string` | `rest-assured/08-maintainable-suites-and-final-project/exercise-1` | schema | `total` in a page is the string `"25"` | A counter that passed through string handling on the way out | A field changed type. | no |
| `lesson-08-item-missing-isbn` | `rest-assured/08-maintainable-suites-and-final-project/exercise-1` | schema | The third item on the page has no `isbn` | One record holds a null, and nulls are left out of the JSON | One item in the list broke the contract. | no |
| `lesson-08-tags-null` | `rest-assured/08-maintainable-suites-and-final-project/exercise-1` | schema | `tags` is `null` instead of an array | A list that was never initialized is written as null | Null is not an empty list. | no |
| `lesson-08-hidden-bug-1` | `rest-assured/08-maintainable-suites-and-final-project/exercise-1` | schema | ISBNs contain hyphens | Data imported in its display format | (none) | yes |
| `lesson-08-hidden-bug-2` | `rest-assured/08-maintainable-suites-and-final-project/exercise-2` | calculation | Discount applies only when subtotal is more than 50.00 | "50.00 or more" written as "more than 50.00" | (none) | yes |
| `lesson-08-hidden-bug-3` | `rest-assured/08-maintainable-suites-and-final-project/exercise-2` | calculation | `lineTotal` equals `unitPrice` | The quantity is never read, so every line counts one copy | (none) | yes |
| `lesson-08-hidden-bug-4` | `rest-assured/08-maintainable-suites-and-final-project/exercise-2` | rounding | Discount is truncated instead of rounded half up | The discount is cut off after two decimals instead of rounded half up | (none) | yes |
| `lesson-08-hidden-bug-5` | `rest-assured/08-maintainable-suites-and-final-project/exercise-2` | calculation | `subtotal` counts only the first line | The loop returns after its first line | (none) | yes |
| `lesson-08-hidden-bug-6` | `rest-assured/08-maintainable-suites-and-final-project/exercise-3` | state | Placing an order does not reduce stock | The stock update is a separate step, and it is skipped | (none) | yes |
| `lesson-08-hidden-bug-7` | `rest-assured/08-maintainable-suites-and-final-project/exercise-3` | state | Ordering more than the stock succeeds | The stock check is missing before the order is stored | (none) | yes |
| `lesson-08-hidden-bug-8` | `rest-assured/08-maintainable-suites-and-final-project/exercise-3` | state | Stock is reduced by twice the quantity | The same decrement runs in two places | (none) | yes |
| `lesson-08-hidden-bug-9` | `rest-assured/08-maintainable-suites-and-final-project/exercise-3` | state | A rejected (`409`) order still reduces stock | Stock is reduced before the check and never put back when the order is refused | (none) | yes |
| `lesson-08-hidden-bug-14` | `rest-assured/08-maintainable-suites-and-final-project/exercise-3` | state | Each `GET /orders/{id}` of the caller's own order reduces stock by the order's quantities again | The stock update was moved into the code that loads an order, so it runs on every read instead of once when the order is placed | (none) | yes |
| `lesson-08-hidden-bug-10` | `rest-assured/08-maintainable-suites-and-final-project/exercise-4` | privacy | Any user can read any order | The order is fetched by id with no check of who it belongs to | (none) | yes |
| `lesson-08-hidden-bug-11` | `rest-assured/08-maintainable-suites-and-final-project/exercise-4` | privacy | Another user's order returns `403` instead of `404` | The ownership check answers "not allowed", which tells the caller that the order exists | (none) | yes |
| `lesson-08-hidden-bug-12` | `rest-assured/08-maintainable-suites-and-final-project/exercise-4` | authentication | `GET /orders` without a token returns `200` and an empty list | A missing user is treated as a user with no orders | (none) | yes |
| `lesson-08-hidden-bug-13` | `rest-assured/08-maintainable-suites-and-final-project/exercise-4` | privacy | `GET /orders` lists every user's orders | The list query has no filter on who the orders belong to | (none) | yes |

## Totals

| Lesson | Graded items | Named bugs | Hidden |
|---|---|---|---|
| 01 | 2 | 5 | 1 |
| 02 | 2 | 5 | 1 |
| 03 | 2 | 5 | 1 |
| 04 | 2 | 5 | 1 |
| 05 | 2 | 5 | 1 |
| 06 | 2 | 6 | 1 |
| 07 | 2 | 5 | 1 |
| 08 | 5 | 5 | 14 |
| **Course** | **19** | **41** | **21** |

Every exercise has at least 3 planted bugs; a final project item has at least 4, all hidden ([TEST-CONDITION-CONTENT-07](../../../docs/testing/test-design/content-and-lessons.md#planted-bug-proofs)).

## Adding a planted bug

1. Add a row here: one bug, where it comes from, a symptom-only hint, the category.
2. Implement it in the Shelf bug registry with the same ID.
3. Update the item's `visibleBugs:` (or `hiddenBugs:`) count in the lesson front-matter.
4. Run the content proofs: `./mvnw -Pcontent verify`. The reference solution must catch it by assertion; for a pair, the bad version must still miss at least one of the pair's planted bugs.

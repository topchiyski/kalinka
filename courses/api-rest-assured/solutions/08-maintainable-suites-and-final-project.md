# Solutions for lesson 08: page schema and the final project

> [Course](../README.md) · [Lesson 08](../lessons/08-maintainable-suites-and-final-project.md) · Code: [schema solution](../src/solutions/java/academy/restassured/lesson08/MaintainableSolutionTest.java), [final project solution](../src/solutions/java/academy/restassured/lesson08/OrdersFinalProjectSolutionTest.java), [solution schema](../src/solutions/resources/schemas/book-page.solution.schema.json)

## Solution 1: page schema

Try the exercise before reading this. The reasoning matters more than the code.

### Reference predictions

The question was: which changes to a page of books would break a client and still answer `200`? These are the conditions worth testing. Some of them have a planted bug in this lesson, and some do not.

- A field disappears from the page.
- A field disappears from one book in the middle of the list, while the first book is fine.
- A field changes type: a number arrives as a string.
- A list arrives as `null`.
- A field is renamed.
- A value leaves its range: a negative stock, an empty title.
- The counters disagree with the list: `total` says 25 and the pages hold fewer books.

The last one is a value, not a shape: no schema catches it. A list that only matched the bugs of this lesson would be a guess at the catalog. Testing is about the rule, so list what the rule rules out.

### Reasoning path

1. **Two levels of structure.** The page object has five required fields. Its `items` array needs its own `items` schema, which applies to **every** element. That is the point: field checks usually look at `items[0]` and nothing else.
2. **Types, then rules.** Each field gets its JSON type first (`integer`, `string`, `number`, `array`). Then the specification rules that make sense for output: ISBN `pattern`, price and stock ranges, title length.
3. **No `additionalProperties: false`.** The service may add optional fields later (lesson mistake 2).

### Key part

```json
"items": {
  "type": "array",
  "items": {
    "type": "object",
    "required": ["id", "title", "author", "isbn", "price", "stock", "tags"],
    "properties": {
      "isbn": { "type": "string", "pattern": "^[0-9]{13}$" },
      "tags": { "type": "array", "maxItems": 5, "items": { "type": "string" } }
    }
  }
}
```

### What each bug teaches

| Planted bug | A weaker test that misses it | Lesson |
|---|---|---|
| `lesson-08-total-as-string` | A schema for `items` only | Page counters are part of the contract. |
| `lesson-08-item-missing-isbn` | Checking `items[0]` | Lists break in the middle. A schema checks every element. |
| `lesson-08-tags-null` | `"tags": {}` (no type) | `null` is a value, not an empty array. Say the type. |

### The red test

The red test validates the same page against a schema someone else wrote. On the bug-free Shelf it fails with a long report. These are the lines that matter:

```text
error: object instance has properties which are not allowed by the schema: ["totalPages"]
    instance: {"pointer":""}
    keyword: "additionalProperties"
    unwanted: ["totalPages"]
```

**Diagnosis.** `// DIAGNOSIS: the schema is wrong. It forbids extra fields and leaves out totalPages, which the specification lists.` The `keyword` line names the rule that failed, and `"pointer":""` places it at the top of the body. Shelf is right: this is mistake 2, a response schema that forbids everything new.

**Reference repair.** The schema lists `totalPages` as a required integer and no longer forbids extra fields, as the reference schema of the exercise does. The repair test validates against [`book-page.solution.schema.json`](../src/solutions/resources/schemas/book-page.solution.schema.json).

Either change alone also turns the test green, and it still catches every bug of the exercise. Only both together follow the specification: the field is part of the page, and a response schema stays open to new fields.

Code: [`MaintainableDiagnosisSolutionTest`](../src/solutions/java/academy/restassured/lesson08/MaintainableDiagnosisSolutionTest.java)

## Final project: Orders

The reference code is in [`OrdersFinalProjectSolutionTest`](../src/solutions/java/academy/restassured/lesson08/OrdersFinalProjectSolutionTest.java). Every method starts with its table of test cases. Here are the three, each with its reasoning.

### Solution 2: Pricing

| Rule | Input | Expected result |
|---|---|---|
| 3: exactly 50.00 gets the discount | book 18 × 4 | subtotal 50.00, discount 5.00, total 45.00 |
| 3: just below 50.00 gets none | book 4 × 5 | subtotal 49.95, discount 0.00, total 49.95 |
| 3: 10 % of the subtotal, rounded half up | book 7 × 5 | subtotal 55.75, discount 5.58, total 50.17 |
| 2: `subtotal` is the sum of every line | book 4 × 1, book 7 × 1 | subtotal 21.14, discount 0.00, total 21.14 |
| 1: `lineTotal` = `unitPrice` × `quantity` | book 7 × 3 | unitPrice 11.15, lineTotal 33.45, subtotal 33.45, discount 0.00, total 33.45 |

**Reasoning.** Each rule in the specification gets at least one row, and each row is chosen so that exactly one plausible bug changes its result. The rounding row needed a price whose discount ends in 5 in the third decimal: 11.15 × 5 = 55.75, and 10 % of that is 5.575. The boundary row needed a basket that lands exactly on 50.00. Writing the table first is what makes those choices visible. The code also checks the first line's `unitPrice` and `lineTotal` in every row, so rule 1 is tested on each basket.

### Solution 3: Stock

The rows run in this order, from the seed data (book 5 stock 1, book 4 stock 100, book 2 stock 3).

| Rule | Input | Expected result |
|---|---|---|
| 1: an order reduces stock by the quantity | book 5 × 1 | `201`, book 5 stock 0 |
| 2: more than the stock is refused | book 5 × 1 again | `409 OUT_OF_STOCK` |
| 1: reduced by exactly the quantity | book 4 × 3 | `201`, book 4 stock 97 |
| 3: reading an order never changes stock | reader, `GET /orders/{id}` of that order, twice | `200` each time, book 4 still 97 |
| 2: refused means no stock changes | book 4 × 1, book 2 × 4 | `409`, book 4 still 97, book 2 still 3 |
| two lines on one book: the check uses their sum | book 2 × 2, book 2 × 2 | `409 OUT_OF_STOCK`, book 2 still 3 |

**Reasoning.** Row 1 uses the boundary (stock 1 to 0). Row 2 is the oversell check at the boundary. Row 3 uses a quantity above 1, so the stock must drop by exactly that quantity. Row 4 reads that order twice, the way a client that retries would, and the stock must stay where the order left it. Row 5 tests "all or nothing" with a basket whose *first* line is valid. A refused order must leave every stock as it was. Row 6 tests the specification's sentence on two lines that name the same book: each line fits the stock, their sum does not.

### Solution 4: Access

One order, placed by reader, then:

| Rule | Input | Expected result |
|---|---|---|
| privacy: another user's order does not exist | reader2, `GET /orders/{id}` of reader's order | `404 ORDER_NOT_FOUND`, never `403` |
| `GET /orders` lists only your own orders | reader2, `GET /orders` | `200`, the list does not contain the order |
| `GET /orders` needs a signed-in user | no token, `GET /orders` | `401` |
| the owner may read the order | reader, `GET /orders/{id}` | `200`, owner `reader` |
| an `ADMIN` may read any order | admin, `GET /orders/{id}` | `200`, owner `reader` |
| `POST /orders` needs a signed-in user | no token, `POST /orders` | `401 UNAUTHENTICATED` |
| an order id with no order | reader, `GET /orders/999` | `404 ORDER_NOT_FOUND` |

**Reasoning.** This is an object-level authorization matrix (OWASP API1). The specification's privacy rule makes `403` a bug, because it confirms that the order exists, so the test asserts `404` exactly. The list endpoint is a second door to the same data and needs its own row. The owner row proves the owner can still read the order, so the test is not passing just because the endpoint is broken for everyone. The last three rows cover the other callers the specification names: the admin, a caller with no token, and an id that names no order.

## The claims of the course

One claim per lesson, as each lesson states it. A claim is held when its lesson's exercise is green on the bug-free Shelf with every bug caught, the hidden one included. For lesson 08 that is exercise 1.

- **01.** I can write an API test that tells the right answer from a wrong status code.
- **02.** I can assert values and types in a JSON response, so a field with the right name but wrong content fails my test.
- **03.** I can test a paged list so that a missing, extra or miscounted item fails my test.
- **04.** I can read a created resource back from its Location header and catch a field that was not stored as sent.
- **05.** I can turn a length or range rule into partition and boundary cases.
- **06.** I can test a partial update for what changed and what did not change.
- **07.** I can turn an access rule into a matrix of callers and status codes, and tell "not signed in" from "not allowed".
- **08.** I can pin a response's shape with a JSON schema, so a missing field, a wrong type or one broken list item fails my test.

## The list of the thirteen bugs

The thirteen bugs of the final project, and where each one comes from.

| Bug | Category | What the bug does | Where it comes from |
|---|---|---|---|
| `lesson-08-hidden-bug-2` | calculation | Discount applies only when subtotal is more than 50.00 | "50.00 or more" written as "more than 50.00" |
| `lesson-08-hidden-bug-3` | calculation | `lineTotal` equals `unitPrice` | The quantity is never read, so every line counts one copy |
| `lesson-08-hidden-bug-4` | rounding | Discount is truncated instead of rounded half up | The discount is cut off after two decimals instead of rounded half up |
| `lesson-08-hidden-bug-5` | calculation | `subtotal` counts only the first line | The loop returns after its first line |
| `lesson-08-hidden-bug-6` | state | Placing an order does not reduce stock | The stock update is a separate step, and it is skipped |
| `lesson-08-hidden-bug-7` | state | Ordering more than the stock succeeds | The stock check is missing before the order is stored |
| `lesson-08-hidden-bug-8` | state | Stock is reduced by twice the quantity | The same decrement runs in two places |
| `lesson-08-hidden-bug-9` | state | A rejected (`409`) order still reduces stock | Stock is reduced before the check and never put back when the order is refused |
| `lesson-08-hidden-bug-14` | state | Each `GET /orders/{id}` of the caller's own order reduces stock by the order's quantities again | The stock update was moved into the code that loads an order, so it runs on every read instead of once when the order is placed |
| `lesson-08-hidden-bug-10` | privacy | Any user can read any order | The order is fetched by id with no check of who it belongs to |
| `lesson-08-hidden-bug-11` | privacy | Another user's order returns `403` instead of `404` | The ownership check answers "not allowed", which tells the caller that the order exists |
| `lesson-08-hidden-bug-12` | authentication | `GET /orders` without a token returns `200` and an empty list | A missing user is treated as a user with no orders |
| `lesson-08-hidden-bug-13` | privacy | `GET /orders` lists every user's orders | The list query has no filter on who the orders belong to |

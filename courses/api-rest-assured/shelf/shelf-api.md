# Shelf API: the system under test

> [Course](../README.md) · **Shelf API** · [Lesson 01](../lessons/01-first-request.md) · [Planted-bug catalog](../authoring/planted-bug-catalog.md)

*Version 1.0.0 · last reviewed 2026-12-03 · served under `/shelf` by the Kalinka server, or inside your test run when Kalinka is not started*

Shelf is a small online bookshop. It is the only system you test in this course. Everything here is the **specification**: when your test and this page disagree with the running service, the service has a bug, and catching that bug is the job.

The service you run normally is correct. While grading, Kalinka also runs your test against copies of Shelf that each carry one planted bug. You never pick a copy yourself: the `systemUnderTest` request specification your test receives does it for you.

## Base address

| What | Value |
|---|---|
| Base path | `/shelf` (the `systemUnderTest` spec already contains host, port and base path, so you write `/books/1`, not the full URL (Uniform Resource Locator, a web address)) |
| Content type | `application/json` for every request and response body |
| Money | `price`, `unitPrice`, `lineTotal`, `subtotal`, `discount` and `total` are JSON numbers written with exactly two decimals, for example `24.50` and `0.00` |
| Ordering | Lists are sorted by `id`, ascending |
| `Location` headers | Always an absolute URL, for example `http://localhost:8080/shelf/books/26` |
| `X-Academy-Identity` header | `kalinka` on every response, so Kalinka can tell its own Shelf from another program on the same port. Your tests do not need it |

## Users

| Username | Password | Role |
|---|---|---|
| `reader` | `reader-pass` | `READER` |
| `reader2` | `reader2-pass` | `READER` |
| `admin` | `admin-pass` | `ADMIN` |

Until [lesson 07](../lessons/07-authentication-and-authorization.md), the `systemUnderTest` spec quietly sends an admin token with every request, so you can focus on one thing at a time. Lesson 07 takes it away and shows you what it was doing.

## Endpoints

### Books

| Method and path | Who | Success | Errors |
|---|---|---|---|
| `GET /books` | anyone | `200` page of books | `400 INVALID_PAGINATION` |
| `GET /books/{id}` | anyone | `200` one book | `400 INVALID_ID` (not a whole number), `404 BOOK_NOT_FOUND` (a whole number with no book, however large) |
| `POST /books` | `ADMIN` | `201` created book, `Location` header | `400 VALIDATION_FAILED`, `401`, `403` |
| `PUT /books/{id}` | `ADMIN` | `200` replaced book | `400`, `401`, `403`, `404` |
| `PATCH /books/{id}` | `ADMIN` | `200` updated book | `400`, `401`, `403`, `404` |
| `DELETE /books/{id}` | `ADMIN` | `204` no body | `401`, `403`, `404` |

**Book**

```json
{
  "id": 1,
  "title": "Testing in the Dark",
  "author": "Mira Ivanova",
  "isbn": "9780000000001",
  "price": 24.50,
  "stock": 12,
  "tags": ["testing", "craft"]
}
```

**Query parameters for `GET /books`**

| Parameter | Rule | Default |
|---|---|---|
| `page` | integer, 1 or more | `1` |
| `size` | integer, 1 to 50 | `10` |
| `author` | exact author name, case-insensitive | no filter |

A page past the last one returns `200` with an empty `items` list. `page=0` or `size=51` returns `400 INVALID_PAGINATION`. A `page` or `size` that is not a whole number, or is larger than 2147483647, returns `400 INVALID_PAGINATION`. An `author` that matches no book returns `200` with an empty `items` list, `total` 0 and `totalPages` 0.

**Page of books**

```json
{ "items": [ /* books */ ], "page": 1, "size": 10, "total": 25, "totalPages": 3 }
```

**Validation rules for `POST` and `PUT`** (`PATCH` applies the same rule to each field it receives)

| Field | Rule |
|---|---|
| `title` | required; 1 to 120 characters after trimming spaces at both ends; whitespace only is invalid |
| `author` | required; 1 to 80 characters after trimming |
| `isbn` | required; exactly 13 digits, no hyphens |
| `price` | required; 0.01 to 9999.99 inclusive; at most 2 decimals |
| `stock` | required; whole number 0 to 10000 inclusive |
| `tags` | optional; at most 5 strings; missing means `[]` |

A body that is not a JSON object gets `400 VALIDATION_FAILED` with an empty `fields` list. Otherwise `fields` names each invalid field once, in the order of this table.

`PUT` replaces a book that exists. It never creates one: a `PUT` to an id with no book gets `404 BOOK_NOT_FOUND`.

`PATCH` changes only the fields present in the request body. Fields that are absent keep their value. A field sent with a value of `0` or `[]` is present and is applied. A field sent as `null` gets `400 VALIDATION_FAILED` naming that field. A `PATCH` with none of the fields above changes nothing and answers `200`.

`DELETE` of a book that is already gone gets `404 BOOK_NOT_FOUND`. On `PUT`, `PATCH` and `DELETE`, an id that is not a whole number gets `400 INVALID_ID`, as on `GET`.

### Authentication

| Method and path | Who | Success | Errors |
|---|---|---|---|
| `POST /auth/token` | anyone | `200` `{ "token": "...", "role": "READER", "expiresIn": 3600 }` | `401 INVALID_CREDENTIALS` |

Request body: `{ "username": "reader", "password": "reader-pass" }`. Any request that is not a matching username and password, including a body that is not valid JSON or misses a field, gets `401 INVALID_CREDENTIALS`. Send the token as `Authorization: Bearer <token>`.

| Situation | Status | `error` |
|---|---|---|
| No `Authorization` header, a header without `Bearer ` before the token, or a token the service did not issue | `401` | `UNAUTHENTICATED` |
| Expired token (issued more than `expiresIn` seconds ago) | `401` | `UNAUTHENTICATED` |
| Valid token, role not allowed | `403` | `FORBIDDEN` |

### Orders

| Method and path | Who | Success | Errors |
|---|---|---|---|
| `POST /orders` | any signed-in user | `201` order, `Location` header | `400 VALIDATION_FAILED`, `401`, `409 OUT_OF_STOCK` |
| `GET /orders` | any signed-in user | `200` JSON array of **your own** orders (empty array if none) | `401` |
| `GET /orders/{id}` | the order's owner, or `ADMIN` | `200` order | `400 INVALID_ID` (not a whole number), `401`, `404 ORDER_NOT_FOUND` (a whole number with no order you may read, however large) |

Request: `{ "lines": [ { "bookId": 7, "quantity": 5 } ] }`

A body that is not a JSON object gets `400 VALIDATION_FAILED` with an empty `fields` list, as for books. An object without a `lines` list of 1 or more lines gets `400 VALIDATION_FAILED` naming `lines`. A line whose `bookId` names no book, or whose `quantity` is not a whole number of 1 or more, gets `400 VALIDATION_FAILED` naming that field, for example `lines[0].quantity` for the first line. Each invalid field is named once, line by line, `bookId` before `quantity`. Two lines may name the same book. The stock check uses their sum.

```json
{
  "id": 1,
  "owner": "reader",
  "lines": [ { "bookId": 7, "quantity": 5, "unitPrice": 11.15, "lineTotal": 55.75 } ],
  "subtotal": 55.75,
  "discount": 5.58,
  "total": 50.17,
  "status": "PLACED"
}
```

**Pricing rules**

1. `lineTotal` = `unitPrice` × `quantity`.
2. `subtotal` = sum of all `lineTotal` values.
3. If `subtotal` is **50.00 or more**, `discount` is 10 % of `subtotal`, rounded **half up** to 2 decimals. Otherwise `discount` is `0.00`.
4. `total` = `subtotal` − `discount`.

**Stock rules**

1. A placed order reduces each book's `stock` by the line's `quantity`.
2. If any line asks for more than the book's current stock, the whole order is rejected with `409 OUT_OF_STOCK`, and **no** stock changes.
3. Reading an order never changes stock.

**Privacy rule.** Another user's order does not exist as far as you are concerned: `GET /orders/{id}` returns `404 ORDER_NOT_FOUND`, never `403`. A `403` would reveal that the order exists.

### Errors

Every error response has this shape:

```json
{ "error": "VALIDATION_FAILED", "message": "human readable", "fields": [ { "field": "title", "message": "must not be blank" } ] }
```

`fields` appears only on `VALIDATION_FAILED`.

### Reset

`POST /reset` returns `204` and restores the seed data below. Tokens issued before a reset stay valid until they expire. Kalinka calls it before every graded run, so each graded run starts from the same data. Your own CI at work will not do this for you: see [lesson 06](../lessons/06-updates-deletes-and-isolation.md).

## Seed data

After a reset, the next book created gets `id` 26 and the next order gets `id` 1. An `id` is never given twice before the next reset: a refused `POST` uses none, and a deleted book's `id` is not given again.

| id | title | author | isbn | price | stock | tags |
|---|---|---|---|---|---|---|
| 1 | Testing in the Dark | Mira Ivanova | `9780000000001` | 24.50 | 12 | testing, craft |
| 2 | The Flaky Test Field Guide | Elena Petrova | `9780000000002` | 12.50 | 3 | automation |
| 3 | Boundaries and Other Lies | Petar Kolev | `9780000000003` | 18.90 | 7 | test-design |
| 4 | Assertions You Can Trust | Ana Dimitrova | `9780000000004` | 9.99 | 100 | automation, java |
| 5 | Status Codes Explained | Georgi Stoyanov | `9780000000005` | 25.00 | 1 | http |
| 6 | Exploring Without a Map | Mira Ivanova | `9780000000006` | 31.00 | 5 | exploratory |
| 7 | A Pocket Book of Oracles | Ivan Georgiev | `9780000000007` | 11.15 | 40 | test-design |
| 8 | Mutants in the Codebase | Petar Kolev | `9780000000008` | 42.00 | 9 | mutation-testing |
| 9 | JSON for Testers | Nadia Hristova | `9780000000009` | 15.75 | 20 | http, json |
| 10 | Pagination Pitfalls | Stefan Iliev | `9780000000010` | 8.40 | 14 | http |
| 11 | Risk Before Coverage | Mira Ivanova | `9780000000011` | 27.30 | 6 | strategy |
| 12 | The Idempotent Mind | Viktor Todorov | `9780000000012` | 19.99 | 11 | http |
| 13 | Contract First | Petar Kolev | `9780000000013` | 33.50 | 4 | contracts |
| 14 | Tokens and Trust | Daria Koleva | `9780000000014` | 22.00 | 8 | security |
| 15 | Planted Bugs | Boris Marinov | `9780000000015` | 14.20 | 25 | mutation-testing |
| 16 | Notes From the Test Bench | Mira Ivanova | `9780000000016` | 17.60 | 10 | craft |
| 17 | Load Without Tears | Kalina Vasileva | `9780000000017` | 38.00 | 2 | performance |
| 18 | The Green Bar Illusion | Todor Angelov | `9780000000018` | 12.50 | 30 | automation |
| 19 | Equivalence Classes in Practice | Yana Nikolova | `9780000000019` | 21.45 | 12 | test-design |
| 20 | Headers Matter | Pavel Ruschev | `9780000000020` | 10.10 | 16 | http |
| 21 | Schemas Without Fear | Sofia Mihaylova | `9780000000021` | 26.80 | 5 | contracts, json |
| 22 | Clean Test Data | Rumen Dobrev | `9780000000022` | 16.30 | 18 | test-data |
| 23 | The Accessible Tester | Lora Pencheva | `9780000000023` | 29.90 | 7 | accessibility |
| 24 | Debugging the Pipeline | Hristo Kirov | `9780000000024` | 34.25 | 3 | ci |
| 25 | Last Page Wins | Desislava Bozhilova | `9780000000025` | 7.50 | 22 | http |

All titles, authors and ISBNs are invented. The ISBNs do not carry a valid check digit, and the specification does not ask for one.

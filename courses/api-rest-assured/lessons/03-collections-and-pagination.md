---
id: rest-assured/03-collections-and-pagination
contract: 2
title: Lists that lose, repeat or miscount
uses: query parameters, collection matchers, pagination
course: rest-assured
order: 3
prerequisites: [rest-assured/02-response-bodies]
time: { study: 0.75, practice: 2.0 }
code: src/test/java/academy/restassured/lesson03
case: { source: "https://ukauthority.com/articles/phe-confirms-file-size-issue-caused-covid-19-undercounting/", checked: 2026-11-18 }
claim: I can test a paged list so that a missing, extra or miscounted item fails my test.
items:
  - { id: rest-assured/03-collections-and-pagination/real-incident-1, type: real-incident }
  - { id: rest-assured/03-collections-and-pagination/theory-1, type: theory }
  - { id: rest-assured/03-collections-and-pagination/example-1, type: example }
  - id: rest-assured/03-collections-and-pagination/bad-and-good-example-1
    type: bad-and-good-example
    visibleBugs: 2
  - { id: rest-assured/03-collections-and-pagination/common-mistake-1, type: common-mistake }
  - { id: rest-assured/03-collections-and-pagination/common-mistake-2, type: common-mistake }
  - { id: rest-assured/03-collections-and-pagination/prediction-1, type: prediction }
  - id: rest-assured/03-collections-and-pagination/exercise-1
    type: exercise
    visibleBugs: 3
    hiddenBugs: 1
  - { id: rest-assured/03-collections-and-pagination/red-test-1, type: red-test, of: rest-assured/03-collections-and-pagination/exercise-1 }
  - { id: rest-assured/03-collections-and-pagination/solution-1, type: solution }
  - { id: rest-assured/03-collections-and-pagination/takeaway-1, type: takeaway }
---

# 03 Lists that lose, repeat or miscount

You will use: query parameters, collection matchers, pagination

> [Course](../README.md) · [Shelf API](../shelf/shelf-api.md) · Previous: [02 Right shape, wrong data](02-response-bodies.md) · Next: [04 Saved, or only said so](04-creating-resources.md)

| | |
|---|---|
| **Prerequisites** | [Lesson 02](02-response-bodies.md) |
| **Why now** | Lesson 02 checked one object; real endpoints return lists, and the final project checks lists of orders |
| **Time** | 0.75 h study + 2.0 h practice |
| **Code** | [`src/test/java/academy/restassured/lesson03`](../src/test/java/academy/restassured/lesson03) |

## Real incident

Public Health England published daily figures of positive COVID-19 results. In 2020, 15,841 positive results from 25 September to 2 October were missing from those figures. The agency said that some files had grown past the largest size its loading step could take.

This incident shows the kind of bug this lesson is about: a list that drops, repeats or miscounts items without an error.

Source: [UKAuthority](https://ukauthority.com/articles/phe-confirms-file-size-issue-caused-covid-19-undercounting/), press quoting the agency, last opened 2026-11-18.

A list can be wrong in more than one way. The theory below names the ways, and how to check each.

## Objectives

1. **Write** requests with query parameters using `queryParam(...)`.
2. **Write** collection assertions with `contains` on the ids, and check the page counters, so that wrong, missing, extra and misordered items fail.
3. **Compute** the items and counters a page must have before you send the request.
4. **Diagnose** a red test by checking its expected numbers against the specification.

## Concepts

| Term | Definition |
|---|---|
| Query parameter | A `name=value` pair after `?` in a URL (Uniform Resource Locator, a web address) that changes what a `GET` returns, for example `?author=Mira%20Ivanova`. |
| Filter | A query parameter that narrows a list to matching items. |
| Pagination | Splitting a long list into pages; the client asks for `page` number and page `size`. |
| Offset | How many items are skipped before a page starts: `(page - 1) * size`. |
| Off-by-one bug | An error where a count or index is one too high or too low. |
| `everyItem(m)` | Matcher that passes only if every element matches `m`. Passes on an empty list too. |
| `contains(a, b, ...)` | Matcher that passes only for exactly these elements in exactly this order. |
| `items.id` | GPath that collects the `id` of every element in `items` into a list. |

## Theory

A list can be wrong in five ways: wrong items, missing items, extra items, wrong order and wrong counters. A test that checks "the list is not empty" rejects none of them.

```mermaid
flowchart LR
  A["25 books, ids 1..25"] --> B["page=2, size=4"]
  B --> C["offset = (2-1) x 4 = 4"]
  C --> D["items: ids 5, 6, 7, 8"]
  D --> E["total 25, totalPages 7"]
```

GPath does most of the work. `items.id` turns a page into the list of its ids, so one matcher can check the whole page. `body("items.id", contains(5, 6, 7, 8))` fails on a wrong id, a missing id, an extra id and a wrong order.

Pagination bugs cluster at edges, so pick inputs that make edges visible:
- **The last page**, because it is the only one that can be short.
- **A size that is not the default**, because a server that ignores `size` looks correct when you ask for the default.
- **A size that does not divide the total**, because round numbers hide arithmetic mistakes. With 25 books and size 4 the last page holds 1 item. With size 5 every page is full, so a mistake in the last page's arithmetic has nowhere to show.

For filters, the trap is that `everyItem(...)` alone is not enough. It passes for an empty list, and it passes when one matching item is missing. Pair it with the exact count, or the exact ids.

## Worked example

[`CollectionsExamplesTest.filterByAuthor`](../src/test/java/academy/restassured/lesson03/CollectionsExamplesTest.java):

```java
given()
    .spec(systemUnderTest)
    .queryParam("author", "Mira Ivanova")
.when()
    .get("/books")
.then()
    .statusCode(200)
    .body("items.author", everyItem(equalTo("Mira Ivanova")))
    .body("items.id", contains(1, 6, 11, 16))
    .body("total", equalTo(4));
```

`queryParam` handles the URL encoding of the space for you.

## Bad and good example

```java
// BAD: "something came back".
.body("items", not(empty()));

// GOOD: only matches, and all of them.
.body("items.author", everyItem(equalTo("Mira Ivanova")))
.body("items.id", contains(1, 6, 11, 16))
.body("total", equalTo(4));
```

**Why.** The bad test is green when the filter is ignored, because the first ten books are not empty. It is also green when one of Mira Ivanova's books is lost. The good test fails on both: `everyItem` rejects the unfiltered page, and `contains` with the exact ids rejects the missing book.

## Common mistakes

**Mistake 1: Testing page 1 with the default size.** It is the one request where most paging mistakes cannot show. Page 1 starts at the first item, and the default size is what the server uses anyway. Test a later page with a size of your choosing.

**Mistake 2: Using `hasItems` when you mean `contains`.** `hasItems(22, 23)` passes if the page also holds ids 1 to 3 from page 1. It checks "at least these", which suits "the list includes my new book", not "this is the exact page".

## Prediction

Name three ways the last page of a 25-book list could be wrong and still look like a page.

Write your three answers in the comment block at the top of the exercise, before you write any code. A guess made before the run makes the run's answer easier to remember. Nothing reads the block, nothing grades it, and skipping it costs nothing.

## Exercise

Open [`CollectionsExerciseTest`](../src/test/java/academy/restassured/lesson03/CollectionsExerciseTest.java). Replace the `// TODO`. If you wrote predictions, they go in the block above it first.

**Requirement:** with the seed data (25 books), `GET /books?page=4&size=7` returns the last page, exactly as the [specification](../shelf/shelf-api.md#books) defines a page of books.

**Done when:** green on the bug-free Shelf, and the run prints `Lesson 03, exercise 1: 4 of 4 bugs caught`. One of the four bugs is hidden: it has no name and no hint. It is there to measure whether your test checks the rule, not only the bugs it was shown.

**Then compare.** The run names each bug your test caught or let through. Tick the predictions that match one. A bug you caught without predicting it: your test was better than your list. A bug you predicted and missed: your list was better than your test. The hidden bug has no name. You see only caught or escaped.

## Red test

Open [`CollectionsDiagnosisTest`](../src/test/java/academy/restassured/lesson03/CollectionsDiagnosisTest.java). Someone else wrote it for the same requirement, and it is red on the bug-free Shelf. Run it and read the failure. Why this item: most red tests you read at work were written by someone else.

1. Write one line after `// DIAGNOSIS:`. Say what is wrong and where: in Shelf, in the test, in its data or in its setup. Nothing reads that line.
2. Repair the test and run it again. The run checks your repair against the bugs of the exercise above.

A repair that deletes or loosens a check until the test is green lets a bug through, and the run says so. This item counts for nothing: not for completion and not on the skill card. It is checked only so that you get a true answer.

Solution: [reasoning and code](../solutions/03-collections-and-pagination.md) (open after you have tried)

## Self-check

Pass standard: all three correct.

1. Compute the ids on `page=3&size=7`, and say why the last page is still the page to test.
2. Why can `everyItem(equalTo("Mira Ivanova"))` pass when the filter is broken?
3. Write the assertion that the page holds exactly ids 8 to 14, in order.

## Takeaways

- Assert lists with `contains` on the ids: one line catches wrong, missing, extra and misordered items.
- Test the last page with a non-default size that does not divide the total.
- Pair `everyItem` with an exact count.

## Claim

I can test a paged list so that a missing, extra or miscounted item fails my test.

## Resources

- Real incident: [UKAuthority, PHE confirms file size issue caused COVID-19 undercounting](https://ukauthority.com/articles/phe-confirms-file-size-issue-caused-covid-19-undercounting/). PHE is Public Health England. Press quoting the agency, last opened 2026-11-18.
- REST Assured usage guide, section "Example 2: JSON" (GPath on collections, `findAll`, `size()`): [github.com/rest-assured/rest-assured/wiki/Usage](https://github.com/rest-assured/rest-assured/wiki/Usage)
- Hamcrest `Matchers` Javadoc, collection matchers `contains`, `hasItems`, `everyItem`: search "hamcrest Matchers javadoc contains everyItem" (`UNVERIFIED_RESOURCE` for the exact page)

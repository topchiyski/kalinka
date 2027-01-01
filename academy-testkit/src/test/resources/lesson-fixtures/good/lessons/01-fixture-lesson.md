---
id: fixture/01-fixture-lesson
title: A fixture lesson for the lesson linter
course: fixture
order: 1
contract: 2
uses: a first request, status codes
claim: I can write a test that tells the right status code from a wrong one.
case: { source: "https://example.org/a-real-incident", checked: 2026-11-29 }
prerequisites: []
time: { study: 0.5, practice: 1.0 }
code: src/test/java/academy/fixture/lesson01
items:
  - { id: fixture/01-fixture-lesson/real-incident-1, type: real-incident }
  - { id: fixture/01-fixture-lesson/theory-1, type: theory }
  - { id: fixture/01-fixture-lesson/example-1, type: example }
  - id: fixture/01-fixture-lesson/bad-and-good-example-1
    type: bad-and-good-example
    visibleBugs: 2
  - { id: fixture/01-fixture-lesson/common-mistake-1, type: common-mistake }
  - { id: fixture/01-fixture-lesson/prediction-1, type: prediction }
  - id: fixture/01-fixture-lesson/exercise-1
    type: exercise
    visibleBugs: 3
    hiddenBugs: 1
  - { id: fixture/01-fixture-lesson/red-test-1, type: red-test, of: fixture/01-fixture-lesson/exercise-1 }
  - { id: fixture/01-fixture-lesson/solution-1, type: solution }
  - { id: fixture/01-fixture-lesson/takeaway-1, type: takeaway }
---

# 01 A fixture lesson for the lesson linter

You will use: a first request, status codes

> [Course](../README.md) · Previous: none · Next: none

## Real incident

A shop's order page answered 200 for an order that did not exist. Customers saw an empty order and wrote to support. The source says the fix was one line.

## Objectives

1. **Write** a test that checks the exact status code.

## Theory

A test is a question with a wrong answer. Now break it on purpose and read the failure message.

| Term | Definition |
|---|---|
| Status code | A number that sums up the answer. |

## Worked example

The example test sends one request and checks the status code.

## Bad and good example

```java
// BAD: it can never fail.
// GOOD: it checks the code the rule gives.
```

**Why.** The bad test passes for every answer. The good test names the code.

## Common mistakes

**Mistake 1: Asserting on habit.** Copying the same code into every test. Read the rule for the case you test.

## Prediction

Before you write the test, name three ways the answer could be wrong and still look fine.

## Exercise

Write the test for an unknown id. A result reads like this: your test passed; it caught 2 of 5 bugs.

## Red test

This test is red with an expired token. Say why in one line, then repair it.

Solution: [reasoning and code](../solutions/01-fixture-lesson.md)

## Takeaways

- Check the exact code the rule gives.

I can write a test that tells the right status code from a wrong one.

## Resources

- A list of status codes: [example.org/status](https://example.org/status)

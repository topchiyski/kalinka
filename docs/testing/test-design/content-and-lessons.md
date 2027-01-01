# Test design: content and lessons

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · [Test design index](README.md)

*Version 1.0.0 · last reviewed 2026-12-16 · test basis: the lesson contract ([lint rules LESSON-RULE-01 to LESSON-RULE-17](#lesson-contract-checks)) · risks: [RISK-02](../risk-register.md#register) (score 20), [RISK-08](../risk-register.md#register)*

Lessons are the product. A broken exercise teaches the wrong thing to everyone who takes it, so lessons are tested like code: by machines for structure and gradability, by a second human for clarity.

## Lesson contract checks

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-CONTENT-01 | Each lesson (the lesson linter) | Passes every lint rule below; each lint rule maps to one clause of the lesson contract | `LessonContractCheck` |

| Lint rule | Contract clause | Check |
|---|---|---|
| LESSON-RULE-01 | Stable ID and contract | Front-matter has `id` matching `<course>/<lesson number>-<lesson>` and says `contract: 2` |
| LESSON-RULE-02 | Theory | Section present; at most 300 words |
| LESSON-RULE-03 | Runnable example | At least one `example` test exists and passes |
| LESSON-RULE-04 | Bad and good example | Both present, with a "why" paragraph |
| LESSON-RULE-05 | Common mistake | At least one `common-mistake` section |
| LESSON-RULE-06 | Live exercise | Scaffolded test method with a `// TODO` body; the `// TODO` contains no matcher name |
| LESSON-RULE-07 | Solution | Solution file and explanation present |
| LESSON-RULE-08 | Takeaways | 1 to 3 bullets |
| LESSON-RULE-09 | Kind of bug and title | Front-matter has `title` and `uses`; the lesson shows a "You will use:" line under its title |
| LESSON-RULE-10 | Real incident | One `real-incident` section before the objectives; at most 120 words; front-matter `case` has a `source` link and a `checked` date |
| LESSON-RULE-11 | Prediction | One `prediction` section before each `exercise` section; the exercise scaffold contains the prediction block with three empty numbered lines |
| LESSON-RULE-12 | Red test | One `red-test` item after the exercise, with a test annotated `@GradedAgainstBugs(of = "<the exercise>")` |
| LESSON-RULE-13 | Claim | Front-matter `claim` is one sentence that starts with "I can"; the same sentence closes the lesson |
| LESSON-RULE-14 | No bug named too early | Front-matter lists counts of bugs, never IDs; every hidden bug ID in the catalog matches `lesson-<lesson>-hidden-bug-<n>` |
| LESSON-RULE-15 | Voice | No prose sentence longer than 25 words |
| LESSON-RULE-16 | Voice | No phrase from the linter's pressure list: guilt, fear of missing out, shame, countdowns, fake social proof, streak or loss language, reward mechanics |
| LESSON-RULE-17 | Voice | No phrase from the linter's list that praises or blames the learner as a person |

Every rule applies to every lesson. LESSON-RULE-15 to LESSON-RULE-17 also read the solution pages that lesson links. The voice rules check words, not tone: one reader, plain words and an example before the principle stay with the human review, TEST-CONDITION-CONTENT-12.

## Lesson IDs

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-CONTENT-02 | Each lesson | Every `@Lesson` value on a test in that lesson is an item ID listed in that lesson's front-matter `items` | `LessonIdConsistencyTest` |
| TEST-CONDITION-CONTENT-03 | Whole course | All IDs unique | `LessonIdConsistencyTest` |
| TEST-CONDITION-CONTENT-04 | A pull request removes or renames an ID that existed on `main` | Fails unless the item that replaces it lists the old ID under `aliases:` | `LessonIdConsistencyTest` |
| TEST-CONDITION-CONTENT-13 | Bug IDs and counts | The catalog's IDs are the Shelf bug registry's IDs plus the IDs in the list of bugs the Shelf does not serve yet, and no ID is in both; each registered bug has the catalog's item, hidden flag and hint; the counts in each lesson's front-matter equal the catalog's counts for that item | `BugCatalogConsistencyTest` |

The lesson ID checks scan `courses/` only: academy-junit's test fixtures carry `@Lesson` IDs that are not lesson items.

## Planted-bug proofs

These are the oracle checks from the [test strategy, section 7](../test-strategy.md#7-the-test-oracle-problem). They run on every bug the Shelf implements, in the PR gate and nightly.

The catalog names every bug of the course; the Shelf implements them lesson by lesson. Each catalog bug that the Shelf does not implement yet has a line in `courses/api-rest-assured/src/content/resources/unserved-bugs.txt`. The list only shrinks: the build fails while it names a bug that the Shelf implements. The same holds for the examples the Shelf cannot serve yet, in `unserved-examples.txt` beside it: the build fails while it names an example that passes.

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-CONTENT-05 | Reference solution of each exercise | Passes on the bug-free Shelf and catches every bug (visible and hidden) | `PlantedBugProofIT` |
| TEST-CONDITION-CONTENT-06 | The lesson's bad example | Passes on the bug-free Shelf and misses at least one bug; the hint shown for that bug is displayed with that bug's category from the [planted-bug catalog](../../../courses/api-rest-assured/authoring/planted-bug-catalog.md) | `PlantedBugProofIT` |
| TEST-CONDITION-CONTENT-07 | Each exercise | Has at least 3 bugs; a final project item has at least 4, all hidden | `BugCatalogConsistencyTest` |
| TEST-CONDITION-CONTENT-08 | Each bug | Is caught by the reference solution through an assertion (GRADER-RULE-2), not by a crash | `PlantedBugProofIT` |
| TEST-CONDITION-CONTENT-09 | Solution files | Compile; each solution whose bugs the Shelf serves passes | `PlantedBugProofIT` |
| TEST-CONDITION-CONTENT-10 | Scaffolded exercise as shipped (with `// TODO`) | Compiles, runs, and fails with the guiding message, never with a compile error | `ScaffoldCompilesTest` |
| TEST-CONDITION-CONTENT-11 | Lesson markdown | All links resolve; Mermaid blocks pass the syntax check | Documentation gate, `MermaidParseTest` |
| TEST-CONDITION-CONTENT-20 | Each red test as shipped | Red in the documented way: it fails on the bug-free Shelf with the documented status or message, or it errors under the named bug | `PlantedBugProofIT` |
| TEST-CONDITION-CONTENT-21 | The reference repair of each red test | Passes on the bug-free Shelf and catches every bug of the exercise it borrows from, by assertion | `PlantedBugProofIT` |
| TEST-CONDITION-CONTENT-22 | Each catalog row | Has an origin sentence | `BugCatalogConsistencyTest` |
| TEST-CONDITION-CONTENT-23 | Each planted bug the Shelf implements | Its own probe fails under it by assertion and passes on the bug-free Shelf; no two bugs fail the same probes | `KillMatrixTest` |
| TEST-CONDITION-CONTENT-24 | Examples, reference solutions and probes the Shelf serves | Examples and reference solutions pass on the bug-free Shelf twenty times in one JVM, and each probe is graded on its one run; the first red is named with its run, its verdict and its reason | `TwentyRunsGreenTest` |
| TEST-CONDITION-CONTENT-25 | Each graded run of lessons 01 to 08: the reference solution of each exercise, of the final project and of each red test, and the good and the bad example | The results page shows what the IDE shows: the same status, the same planted bugs in the same order with the same verdicts, no hint on a hidden bug, and the same count of bugs caught | `VerdictComparisonTest`, `IdeBrowserVerdictsIT` |

TEST-CONDITION-CONTENT-06 is checked for its hint today: the hint shown for the missed bug is the catalog's hint for that bug. The grading engine does not show a bug's category yet, so that half of TEST-CONDITION-CONTENT-06 is not checked.

## Plain names

Names and text a learner or contributor reads use whole words. The short forms that stay are on the keep list, `academy-testkit/src/test/resources/plain-names/keep-list.txt`, each with its full form. Whole English words written in capitals, such as a verdict, are on `capital-words.txt` beside it.

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-CONTENT-26 | Every public file: its file and folder names, Java names, prose and other text | No old short form in any name or text, and in prose no run of two or more capitals that the keep list or the capital words do not have | `PlainNamesTest` |
| TEST-CONDITION-CONTENT-27 | One breaking fixture per kind: a file name, an identifier part, a constant part, a prose acronym, a lowercase short form, a code span | The check reports each fixture as its kind | `PlainNamesTest` |

The words themselves are on the [word list](../../../contracts/word-list.md): each plain word, what it means, the old terms it replaces, and where an old term is banned. A term banned everywhere counts in names, keys and every text; a term banned in prose counts in Markdown text and code spans, Java comments and YAML only.

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-CONTENT-28 | Every public file: its file and folder names, Java names, prose and other text | No old term of the word list where the list bans it | `PlainWordsTest` |
| TEST-CONDITION-CONTENT-29 | One breaking fixture per kind: a file name, an identifier, prose, a heading, a front-matter key, a JSON key; a word list whose word is on the keep list, and one whose word is a run of capitals | The check reports each fixture as its kind, and refuses both word lists | `PlainWordsTest` |

The check reads the public paths listed beside the keep list. It splits names into words at camel case, underscores, dots and dashes, and checks each word against the old forms; a constant's words are never read as acronyms. Fenced Markdown blocks, Java string literals and files that are not Markdown, Java or YAML get the old forms only, never the acronym gate.

## Java rules

Kalinka's own Java follows rules that a build check reads: names in whole words, no anonymous, inner or local classes, nested classes private to one class, a class of static members final with one private constructor, AssertJ for every assertion in Kalinka's own tests, and Javadoc on every public type and method of production code but never on a private member. `_` stands only for an unused catch or lambda parameter. Production code and the launcher print nothing to the console themselves: no `System.out`, no `System.err` and no `printStackTrace()`. A line for the learner goes through `LearnerConsole`, and the two classes that may print are named in a dated list, `console-writers.txt`, one line each with its file, its reason and a review date. A table in the check, `PathTable`, says which rules each folder gets: a learner's tests and solutions get the naming and class shape rules only, so they can assert as a learner does, and the fixtures of other checks get none.

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-CONTENT-30 | Every Java file in the repository, read by the rules of its row in the path table | No finding of any rule of its row, and no Java file that no row names | `CodeRulesRepositoryTest` |
| TEST-CONDITION-CONTENT-31 | One breaking fixture per kind: an assertion library, a one-letter name, an anonymous class, an inner class, a local class, a class of static members, a nested class that is not private, a missing Javadoc, a Javadoc on a private member, a print to the console; and one file of the shapes the rules allow | The check reports each fixture as its kind, and the allowed shapes give no finding | `CodeRulesFixtureTest` |
| TEST-CONDITION-CONTENT-32 | A Javadoc with an inline tag that is never closed, compiled with the Javadoc check arguments of the root pom | The compile fails on the Javadoc | `CodeRulesFixtureTest` |
| TEST-CONDITION-CONTENT-33 | One file per form of a console print: `System.out.println`, `System.err.print`, `printStackTrace()` | One finding in each file, of the console print kind | `CodeRulesFixtureTest` |
| TEST-CONDITION-CONTENT-34 | A class that prints, once in the file a list of console writers names for it and once in a file the list does not name; and a list line without five fields | The listed class gives no console print finding, the unlisted one gives one, and the short line is refused | `ConsoleWritersTest` |

A broken Javadoc in production code fails the build in the compiler itself: the root pom turns on the compiler's Javadoc check, every group but missing comments, for Kalinka's packages. Missing comments are the build check's, by the rule above.

## Human review

| ID | Check | How |
|---|---|---|
| TEST-CONDITION-CONTENT-12 | Hints guide without giving the answer; takeaways are actionable; the theory is correct | A second person does the exercise cold and files a [session sheet](../exploratory/session-sheet-template.md); required by the [definition of done](../quality-gates.md#definition-of-done) |

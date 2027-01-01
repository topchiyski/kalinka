# Contributing to Kalinka

Thank you for helping. This page explains how to build Kalinka, what to check before you open a pull request, and what we can and cannot take on.

Everyone who takes part follows the [code of conduct](CODE_OF_CONDUCT.md). To report a security problem, follow [SECURITY.md](SECURITY.md) instead of opening an issue.

## Clone and build

You need git and JDK 25. The Maven Wrapper brings Maven.

```sh
git clone https://github.com/topchiyski/kalinka.git
cd kalinka
./mvnw -B verify
```

On Windows, run `.\mvnw.cmd -B verify`. To start the course locally, see [Run it](README.md#run-it) in the README.

## Checks you can run before a pull request

CI runs the build, link and workflow checks on every pull request. Running them first saves a round trip. The dash check runs only on your machine, so please run it.

| Check | Command |
|---|---|
| Build and tests | `./mvnw -B verify` |
| Browser tests (they need Node, see [browser-tests/README.md](browser-tests/README.md)) | `npm ci --prefix browser-tests --ignore-scripts`, then `npm --prefix browser-tests run browsers` and `npm --prefix browser-tests test` |
| Links in Markdown files | `lychee --offline --include-fragments --no-progress 'docs/**/*.md' 'courses/**/*.md' 'browser-tests/*.md' '*.md'` |
| GitHub Actions workflows | `actionlint` |
| No em or en dashes | `rg -n --hidden -g '!.git/**' '[\x{2013}\x{2014}]' -g '*.md' -g '*.yml' -g '*.yaml' -g '*.java' -g '*.sh' -g '*.json' -g '*.ts' -g '*.mjs' .` |

[lychee](https://github.com/lycheeverse/lychee), [actionlint](https://github.com/rhysd/actionlint) and [ripgrep](https://github.com/BurntSushi/ripgrep) are separate installs. The dash check must print nothing.

## How we write

- No em dashes or en dashes in any file.
- Plain language and short sentences. US spelling.
- Whole words in names and text. The short forms that stay are on the [keep list](academy-testkit/src/test/resources/plain-names/keep-list.txt), each with its full form; English words written in capitals, such as `CAUGHT`, are on the [capital words list](academy-testkit/src/test/resources/plain-names/capital-words.txt). The build fails on any other short form.
- One plain word per idea. The [word list](contracts/word-list.md) names each word, what it means and the old terms it replaces; the build fails on an old term where the list bans it.
- One reader per file. A lesson is written for one audience, not for everyone at once.
- Feedback to a learner states what was caught and what escaped. It praises the catch, never the person.
- No urgency, no guilt, no countdowns, and no fake social proof.
- No numbers the repository cannot back up.

## Lessons and their IDs

Every lesson follows the same structure, and every graded item has a stable ID such as `rest-assured/03-collections-and-pagination/exercise-1`. The [course page](courses/api-rest-assured/README.md#4-lessons) lists the lessons and their graded items. [For authors](courses/api-rest-assured/README.md#for-authors) on the same page links the planted-bug catalog, the lesson format and the definition of done. The [content test spec](docs/testing/test-design/content-and-lessons.md#lesson-ids) describes the ID scheme and the checks every lesson must pass.

A lesson change is ready when its reference solution catches every planted bug and its bad example misses at least one.

Contributions must not include certification marks, text copied from a certification syllabus, or exam-style questions.

## A good issue

- Use a template: bug report, wrong grade, or lesson feedback.
- One problem per issue.
- Give the lesson or exercise ID when there is one, your operating system and JDK, and the steps to reproduce.
- Never paste your `events.jsonl`. It may contain your user name or local paths.
- For a setup problem, attach a setup bundle from `./academy diagnose`, after you have looked inside it. A grade dispute bundle never goes to an issue: send it to feedback@kalinka.academy. The [bundle guide](docs/diagnostic-bundle.md) says how.

## A good pull request

- One change per pull request, linked to its issue.
- Fill in the [pull request template](.github/pull_request_template.md). Its checklist is the definition of done.
- A bug fix comes with a test that failed before the fix.
- All checks green.

## What happens next

You get a first reply to every issue and pull request within 7 days. It may be a question, a review, or a clear decision.

## Scope

Kalinka builds courses where your test is graded by the bugs it catches. Courses for the Java testing world come first, on the same grader. Courses for other stacks come later.

A request outside this scope gets a clear no with the reason, so you are not left waiting.

## License of contributions

Kalinka is licensed under the [Apache License 2.0](LICENSE). Unless you state otherwise, a contribution you submit is licensed under the same terms, as section 5 of the license says.

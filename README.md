<p align="center"><img src="docs/assets/kalinka-banner.svg" width="100%" alt="A red ladybug beside the name Kalinka and the line: Tests graded by the bugs they catch. Free and open source, by Stoyan Topchiyski."></p>

# Kalinka

[![ci](https://github.com/topchiyski/kalinka/actions/workflows/ci.yml/badge.svg)](https://github.com/topchiyski/kalinka/actions/workflows/ci.yml)

**A free, open source place to learn testing. Your tests are graded by the bugs they catch, not by going green.**

Kalinka runs in your IDE (integrated development environment). A green test proves that the test ran. It does not prove that the test can catch a bug. So every exercise in Kalinka is graded by whether your test catches bugs planted in a small system under test that runs on your own machine.

## Start here

1. Install git and JDK 25 (Java Development Kit), from any vendor. On Linux, install `unzip` too. An IDE helps: IntelliJ IDEA, a Java IDE, with its free features is enough.
2. Clone this repository and go into its folder:

   ```sh
   git clone https://github.com/topchiyski/kalinka.git
   cd kalinka
   ```

3. Start Kalinka there: `./academy` on macOS and Linux, `.\academy.cmd` on Windows. The first start downloads Maven and the test libraries, so give it some minutes. Keep the terminal open: Kalinka runs until you press Ctrl+C in it. The command builds the project, starts a local server on port 8080 and opens Today, the start page, in your browser.
4. Open [lesson 01](courses/api-rest-assured/lessons/01-first-request.md) and write its exercise. Click the green arrow next to the test in your IDE: the IDE test tree shows each planted bug as caught or escaped, and so does the results page.

## Mission and vision

**Mission:** Kalinka gives every tester a free, open way to practice catching real bugs and to prove it.

**Vision:** Hiring and upskilling in testing judged by bugs caught, not courses completed.

The course and the grader are free forever. Instructor time and verification against unseen bugs are how the project pays for itself.

## Status

Status: course 1, API testing in Java, is complete: 8 lessons, 19 graded items, 62 planted bugs. The [roadmap](docs/roadmap.md) says what comes next.

What works today:

- `./academy` builds the project, starts a local server on port 8080 and opens Today, the start page, in your browser. Its menu leads to the lessons and to the results page, where test runs from your IDE show up.
- `./academy --self-test` checks your clone end to end.
- Every exercise in course 1 is graded against its planted bugs when you run it from your IDE. The IDE test tree and the results page show each bug as caught, escaped or errored.

What does not work yet:

- The Open in IDE button opens your IDE on Windows only. On macOS and Linux the page gives you the file and the line, and you open it by hand.
- The run setting "Start Kalinka" is there for IntelliJ IDEA only. With Visual Studio Code, start Kalinka from a terminal.
- The browser pages for the guides, the skill card, help and settings.

## Requirements

- git
- JDK 25, from any vendor. You do not install Maven: the Maven Wrapper downloads it on the first run.
- On Linux, also `unzip`: without it the first start cannot unpack Maven.
- Windows, macOS or Linux.
- An IDE. IntelliJ IDEA with its free features is enough.

The first run needs internet access to download Maven and the test libraries.

## Run it

From the repository root:

```sh
./academy                 # build if needed, start the server on port 8080, open the browser
./academy --no-browser    # the same, without opening the browser
./academy --self-test     # check this clone end to end
./academy diagnose        # make a bundle to send with a bug report
```

On Windows, run `.\academy.cmd` with the same options, in PowerShell or in the Command Prompt. The [bundle guide](docs/diagnostic-bundle.md) says what a bundle holds and where to send it.

`./academy` exits with 2 when port 8080 is in use and with 3 when Java is older than 25. `--self-test` exits with 0 when all steps pass and with 1 when a step failed; a busy port 8080 counts as a failed step. `diagnose` exits with 0 when it wrote a bundle and with 1 when it wrote none.

## Course 1: API testing in Java

You write API (application programming interface) tests in Java with JUnit, the Java test framework, and REST Assured, a Java library for testing web APIs, against Shelf, a small bookshop service that runs on your machine.
Each test must pass against the bug-free Shelf and fail against every copy of Shelf with a planted bug.
Eight lessons take you from a first request to a test set for a whole feature.

Start with the [course page](courses/api-rest-assured/README.md).

## How it is tested

Kalinka holds its own code to the bar it sets for learners: mutation testing checks that its tests catch planted faults, not just that they go green. The quality gates, the checks every change must pass, are content, grading integrity, setup, learner data and release. Today every pull request runs the build and its tests, a guard that keeps learner data out of the repository, and link and workflow checks. Every change on `main` also runs a fresh-clone setup check on Windows, macOS and Linux, and mutation testing. The content and grading integrity checks grow with the grading engine. The [testing hub](docs/testing/README.md) explains what is tested and why. The [DevOps hub](docs/devops/README.md) explains how the project is built, checked and released.

## Contributing

Contributions are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md). Everyone who takes part follows the [code of conduct](CODE_OF_CONDUCT.md).

To report a security problem, follow [SECURITY.md](SECURITY.md). Please do not open a public issue for it.

## About the name

Kalinka (калинка) is Bulgarian for ladybug, the garden's natural bug hunter: your tests are the ladybug, the planted bugs are the pests. The project is named after my mother, Kalinka, and dedicated to her.

## About the author

I'm **Stoyan Topchiyski**, a test automation engineer and the creator of Kalinka.

Questions, ideas, or something I got wrong? Write to me on [LinkedIn](https://www.linkedin.com/in/stoyan-topchiyski/). All my work and all my accounts are on [my GitHub page](https://github.com/topchiyski).

## License

Kalinka, code and course content, is licensed under the [Apache License 2.0](LICENSE).

Third-party material keeps its own license:

- Maven Wrapper (`mvnw`, `mvnw.cmd`, `.mvn/wrapper/`): Apache License 2.0, from the Apache Software Foundation.

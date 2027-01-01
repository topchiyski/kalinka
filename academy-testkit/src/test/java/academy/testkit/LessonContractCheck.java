package academy.testkit;

import academy.testkit.DocsChecker.Finding;
import academy.testkit.LessonPage.Section;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The lesson linter (TEST-CONDITION-CONTENT-01): the content test spec's lint rules, applied to every lesson of one
 * course. Every lesson is under {@code contract: 2} (LESSON-RULE-01), and every rule applies to it. It reads files
 * and never changes a lesson.
 */
final class LessonContractCheck {

    static final String LINT = "academy-testkit/src/test/resources/lint/";

    private static final Pattern FILE_NUMBER = Pattern.compile("^([0-9]{2})-");
    private static final Pattern LESSON_ID = Pattern.compile("[a-z][a-z0-9-]*/[0-9]{2}-[a-z0-9-]+");
    private static final Pattern BUG_ID = Pattern.compile("[a-z]+-[0-9]{2}-[a-z0-9-]+");
    private static final Pattern NUMBERED_SOLUTION = Pattern.compile("Solution [0-9]+(?::.*)?");
    private static final Pattern WEB_LINK = Pattern.compile("https?://\\S+");
    private static final Pattern ISO_DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    private static final Pattern CLAIM = Pattern.compile("I can [^.!?]+\\.");
    private static final List<String> PREDICTION_LINES = List.of("// 1.", "// 2.", "// 3.");
    // The text after a heading's hashes that names an item's section, by the item's kind.
    private static final Map<String, String> LABELS = Map.of("real-incident", "Real incident", "theory", "Theory",
            "bad-and-good-example", "Bad and good example", "prediction", "Prediction", "exercise", "Exercise",
            "red-test", "Red test", "solution", "Solution", "takeaway", "Takeaways");
    private static final int THEORY_WORDS = 300;
    private static final int MAX_TAKEAWAYS = 3;
    private static final int CASE_WORDS = 120;
    private static final int SENTENCE_WORDS = 25;
    private static final int CONTRACT = 2;
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.?!])\\s+");

    /** Everything the rules read for one lesson. */
    private record Lesson(Path course, Path file, FrontMatter front, LessonPage page, List<TestSource.Method> tests,
                          List<TestSource.Method> solutions, List<LessonPage> solutionPages) {

        String id() {
            return front.text("id").orElse(file.getFileName().toString());
        }

        /** The two digits the file name starts with, or an empty text when it starts with none. */
        String number() {
            Matcher number = FILE_NUMBER.matcher(file.getFileName().toString());
            return number.find() ? number.group(1) : "";
        }

        String where(Path in, int line) {
            return pathOf(in) + " line " + line;
        }

        String pathOf(Path in) {
            return course.relativize(in).toString().replace('\\', '/');
        }

        /** The lesson page and the solution pages it links: the pages the voice rules read. */
        List<LessonPage> pages() {
            List<LessonPage> pages = new ArrayList<>(List.of(page));
            pages.addAll(solutionPages);
            return List.copyOf(pages);
        }

        String where(int line) {
            return where(file, line);
        }

        /** The front-matter line that names the item. */
        String whereItem(String itemId) {
            return where(front.lineOf(itemId));
        }

        String whereItems() {
            return where(front.lineOf("items:"));
        }
    }

    /** A matcher factory name and how it shows in a TODO line: a plain English word only as a call. */
    private record MatcherName(String name, Pattern pattern) {

        static MatcherName of(String entry) {
            String name = entry.endsWith("(") ? entry.substring(0, entry.length() - 1) : entry;
            String after = entry.endsWith("(") ? "\\s*\\(" : "(?![A-Za-z0-9_$])";
            return new MatcherName(name, Pattern.compile("(?<![A-Za-z0-9_$])" + Pattern.quote(name) + after));
        }
    }

    /** One row of the course's planted-bug catalog. */
    record CatalogRow(String bug, String item, boolean hidden, int line) {
    }

    private final Path course;
    private final Ledger known;
    private final List<MatcherName> matchers;
    private final BannedPhrases pressure;
    private final BannedPhrases person;

    LessonContractCheck(Path course, Ledger known) {
        Path lint = RepoRoot.find().resolve(LINT);
        this.course = course;
        this.known = known;
        this.matchers = Ledger.read(lint.resolve("matcher-names.txt")).entries().stream()
                .map(entry -> MatcherName.of(entry.word(0))).toList();
        this.pressure = BannedPhrases.read(lint.resolve("pressure-phrases.txt"));
        this.person = BannedPhrases.read(lint.resolve("person-phrases.txt"));
    }

    /** The findings of every lesson in the course, without the known ones. */
    List<Finding> findings() {
        return raw().stream()
                .filter(finding -> known.entries().stream().noneMatch(entry -> matches(entry, finding)))
                .toList();
    }

    /** Known findings the linter no longer reports: the lesson was fixed, so its line must go. */
    List<Finding> staleKnownFindings() {
        List<Finding> raw = raw();
        List<Finding> stale = new ArrayList<>();
        for (Ledger.Entry entry : known.entries()) {
            if (raw.stream().noneMatch(finding -> matches(entry, finding))) {
                stale.add(new Finding("known-finding", entry.word(1) + " " + entry.word(2), known.file().getFileName()
                        + " line " + entry.line() + ": " + entry.word(0)
                        + " no longer reports this, so the lesson is fixed. "
                        + "Delete the line."));
            }
        }
        return List.copyOf(stale);
    }

    private List<Finding> raw() {
        List<CatalogRow> catalog = catalog(course);
        List<Finding> all = new ArrayList<>();
        for (Path file : lessonFiles()) {
            all.addAll(lint(lesson(file), catalog));
        }
        return List.copyOf(all);
    }

    private List<Finding> lint(Lesson lesson, List<CatalogRow> catalog) {
        List<Finding> findings = new ArrayList<>();
        findings.addAll(stableId(lesson));
        findings.addAll(theory(lesson));
        findings.addAll(runnableExample(lesson));
        findings.addAll(badAndGoodExample(lesson));
        findings.addAll(commonMistake(lesson));
        findings.addAll(liveExercise(lesson));
        findings.addAll(solution(lesson));
        findings.addAll(takeaways(lesson));
        findings.addAll(noBugNamedTooEarly(lesson, catalog));
        findings.addAll(kindOfBugTitle(lesson));
        findings.addAll(toolSkills(lesson));
        findings.addAll(realIncident(lesson));
        findings.addAll(prediction(lesson));
        findings.addAll(diagnosis(lesson));
        findings.addAll(claim(lesson));
        findings.addAll(shortSentences(lesson));
        findings.addAll(noPressure(lesson));
        findings.addAll(praiseTheCatch(lesson));
        return findings;
    }

    private static List<Finding> stableId(Lesson lesson) {
        // LESSON-RULE-01: the id is <course>/<the file name without .md>, order is the file's two-digit number,
        // and the lesson says which contract it follows.
        if (lesson.number().isEmpty()) {
            return List.of(finding("LESSON-RULE-01", lesson.id() + " file-name", lesson.where(1), "the file name "
                    + "does not start with the lesson's two-digit number. Rename it, for example "
                    + "01-first-request.md."));
        }
        List<Finding> findings = new ArrayList<>();
        String name = lesson.file().getFileName().toString().replaceFirst("\\.md$", "");
        String expected = lesson.front().text("course").orElse("") + "/" + name;
        if (!LESSON_ID.matcher(lesson.id()).matches() || !lesson.id().equals(expected)) {
            findings.add(finding("LESSON-RULE-01", lesson.id() + " id", lesson.where(lesson.front().lineOf("id:")),
                    "the id is " + lesson.id() + ", but the course and the file name make it " + expected
                            + ". Make the id the course, a slash and the file name without .md."));
        }
        OptionalInt order = lesson.front().number("order");
        if (order.isEmpty() || order.getAsInt() != Integer.parseInt(lesson.number())) {
            findings.add(finding("LESSON-RULE-01", lesson.id() + " order",
                    lesson.where(lesson.front().lineOf("order:")),
                    "order must be " + Integer.parseInt(lesson.number()) + ", the number in the file name."));
        }
        OptionalInt contract = lesson.front().number("contract");
        if (contract.isEmpty() || contract.getAsInt() != CONTRACT) {
            findings.add(finding("LESSON-RULE-01", lesson.id() + " contract",
                    lesson.where(lesson.front().lineOf("contract:")),
                    "the front-matter must say contract: " + CONTRACT + ", the lesson contract every rule here "
                            + "checks. Add the line after order."));
        }
        return findings;
    }

    private static List<Finding> theory(Lesson lesson) {
        // LESSON-RULE-02: a section headed with the theory item's label, at most 300 words of prose (code and
        // diagrams left out).
        List<FrontMatter.Item> theories = lesson.front().items("theory");
        if (theories.isEmpty()) {
            return List.of(finding("LESSON-RULE-02", lesson.id() + " theory", lesson.whereItems(),
                    "the front-matter lists no theory item. Add the theory section as an item."));
        }
        List<Finding> findings = new ArrayList<>();
        for (FrontMatter.Item theory : theories) {
            Optional<Section> section = sectionOf(lesson, theory);
            if (section.isEmpty()) {
                findings.add(missingHeading("LESSON-RULE-02", lesson, theory, "theory"));
            } else if (section.get().proseWords() > THEORY_WORDS) {
                findings.add(finding("LESSON-RULE-02", theory.id() + " words",
                        lesson.where(section.get().heading().number()), "the theory has "
                                + section.get().proseWords() + " words; the limit is " + THEORY_WORDS
                                + ". Cut it to one idea."));
            }
        }
        return findings;
    }

    private static List<Finding> runnableExample(Lesson lesson) {
        // LESSON-RULE-03: at least one example item, each with a test in the code folder. That it passes is a
        // run's job.
        List<FrontMatter.Item> examples = lesson.front().items("example");
        if (examples.isEmpty()) {
            return List.of(finding("LESSON-RULE-03", lesson.id() + " example", lesson.whereItems(),
                    "the front-matter lists no example item. Add a worked example and its test."));
        }
        return examples.stream()
                .filter(example -> testsOf(lesson.tests(), example.id()).isEmpty())
                .map(example -> finding("LESSON-RULE-03", example.id() + " test", lesson.whereItem(example.id()),
                        "no test in the code folder carries @Lesson(\"" + example.id() + "\"). Add its test."))
                .toList();
    }

    private static List<Finding> badAndGoodExample(Lesson lesson) {
        // LESSON-RULE-04: both halves on the page and in the code, and a "why" paragraph. One ID for both halves
        // is fine.
        List<FrontMatter.Item> pairs = lesson.front().items("bad-and-good-example");
        if (pairs.isEmpty()) {
            return List.of(finding("LESSON-RULE-04", lesson.id() + " pair", lesson.whereItems(),
                    "the front-matter lists no bad-and-good-example item. Add the bad and good example."));
        }
        List<Finding> findings = new ArrayList<>();
        for (FrontMatter.Item pair : pairs) {
            Optional<Section> section = sectionOf(lesson, pair);
            if (section.isEmpty()) {
                findings.add(missingHeading("LESSON-RULE-04", lesson, pair, "pair"));
            } else {
                findings.addAll(pageHalves(lesson, pair, section.get()));
            }
            findings.addAll(codeHalves(lesson, pair));
        }
        return findings;
    }

    private static List<Finding> pageHalves(Lesson lesson, FrontMatter.Item pair, Section section) {
        String heading = lesson.where(section.heading().number());
        List<Finding> findings = new ArrayList<>();
        for (String half : List.of("// BAD", "// GOOD")) {
            if (!section.hasLineStartingWith(half)) {
                String key = half.equals("// BAD") ? " bad-half" : " good-half";
                findings.add(finding("LESSON-RULE-04", pair.id() + key, heading,
                        "the pair shows no line that starts with " + half + ". Show both halves on the page."));
            }
        }
        if (!section.hasLineStartingWith("**Why.**")) {
            findings.add(finding("LESSON-RULE-04", pair.id() + " why", heading,
                    "the pair has no paragraph that starts with **Why.**. Say why the bad half misses a bug."));
        }
        return findings;
    }

    private static List<Finding> codeHalves(Lesson lesson, FrontMatter.Item pair) {
        List<TestSource.Method> tests = testsOf(lesson.tests(), pair.id());
        List<Finding> findings = new ArrayList<>();
        if (tests.stream().noneMatch(TestSource.Method::badExample)) {
            findings.add(finding("LESSON-RULE-04", pair.id() + " bad-example-test", lesson.whereItem(pair.id()),
                    "no test of " + pair.id() + " carries @BadExample. Add the bad half to the code folder."));
        }
        if (tests.stream().allMatch(TestSource.Method::badExample)) {
            findings.add(finding("LESSON-RULE-04", pair.id() + " good-test", lesson.whereItem(pair.id()),
                    "every test of " + pair.id() + " carries @BadExample. Add the good half to the code folder."));
        }
        return findings;
    }

    private static List<Finding> commonMistake(Lesson lesson) {
        // LESSON-RULE-05: at least one common-mistake item, each a paragraph under "Common mistakes" that leads
        // with "Mistake n:" in bold, n the item's number, even when the lesson has one mistake.
        List<FrontMatter.Item> mistakes = lesson.front().items("common-mistake");
        if (mistakes.isEmpty()) {
            return List.of(finding("LESSON-RULE-05", lesson.id() + " mistake", lesson.whereItems(),
                    "the front-matter lists no common-mistake item. Add at least one common mistake."));
        }
        Optional<Section> section = lesson.page().section("Common mistakes");
        return mistakes.stream()
                .filter(mistake -> section.isEmpty() || !section.get().hasLineStartingWith(leadOf(mistake)))
                .map(mistake -> finding("LESSON-RULE-05", mistake.id() + " lead", lesson.whereItem(mistake.id()),
                        "no paragraph under Common mistakes starts with " + leadOf(mistake) + ". Lead the "
                                + "mistake with " + leadOf(mistake) + " and its title in bold."))
                .toList();
    }

    private static String leadOf(FrontMatter.Item mistake) {
        return "**Mistake " + numberOf(mistake) + ":";
    }

    private List<Finding> liveExercise(Lesson lesson) {
        // LESSON-RULE-06: each scaffolded exercise has a // TODO that names no matcher. A final project item
        // ships no scaffold.
        if (lesson.front().items("exercise").isEmpty()) {
            return List.of(finding("LESSON-RULE-06", lesson.id() + " exercise", lesson.whereItems(),
                    "the front-matter lists no exercise item. Add the live exercise."));
        }
        List<Finding> findings = new ArrayList<>();
        for (FrontMatter.Item exercise : scaffolded(lesson)) {
            List<TestSource.Method> scaffolds = testsOf(lesson.tests(), exercise.id());
            if (scaffolds.isEmpty()) {
                findings.add(finding("LESSON-RULE-06", exercise.id() + " scaffold", lesson.whereItem(exercise.id()),
                        "no test in the code folder carries @Lesson(\"" + exercise.id() + "\"). Add the scaffold."));
            } else if (scaffolds.stream().allMatch(scaffold -> scaffold.todoLines().isEmpty())) {
                findings.add(finding("LESSON-RULE-06", exercise.id() + " todo", lesson.whereItem(exercise.id()),
                        "the scaffold of " + exercise.id() + " has no // TODO line. Say there what to write."));
            }
            findings.addAll(matcherNames(lesson, exercise, scaffolds));
        }
        return findings;
    }

    private List<Finding> matcherNames(Lesson lesson, FrontMatter.Item exercise, List<TestSource.Method> scaffolds) {
        Map<String, Finding> named = new LinkedHashMap<>();
        for (TestSource.Method scaffold : scaffolds) {
            for (TestSource.Line line : scaffold.todoLines()) {
                for (MatcherName matcher : matchers) {
                    if (matcher.pattern().matcher(line.text()).find()) {
                        named.putIfAbsent(matcher.name(), finding("LESSON-RULE-06",
                                exercise.id() + " " + matcher.name(), lesson.where(scaffold.file(), line.number()),
                                "the TODO names the matcher " + matcher.name() + ". Name the goal and let the "
                                        + "learner choose the matcher."));
                    }
                }
            }
        }
        return List.copyOf(named.values());
    }

    private static List<Finding> solution(Lesson lesson) {
        // LESSON-RULE-07: a linked solution page has a heading with each solution item's label and gives its
        // reasoning; a solution test carries the item.
        List<FrontMatter.Item> solutions = lesson.front().items("solution");
        if (solutions.isEmpty()) {
            return List.of(finding("LESSON-RULE-07", lesson.id() + " solution", lesson.whereItems(),
                    "the front-matter lists no solution item. Add the solution and its reasoning."));
        }
        List<Finding> findings = new ArrayList<>();
        for (FrontMatter.Item solution : solutions) {
            String label = labelOf(lesson, solution);
            Optional<LessonPage> page = lesson.solutionPages().stream()
                    .filter(solutionPage -> solutionPage.sectionLabeled(label).isPresent())
                    .findFirst();
            if (page.isEmpty()) {
                findings.add(finding("LESSON-RULE-07", solution.id() + " page", lesson.whereItem(solution.id()),
                        "no solution page that the lesson links has a heading that reads \"" + label + "\" or \""
                                + label + ": <title>\". Write that heading on its page."));
            } else if (!givesReasoning(page.get(), label)) {
                findings.add(finding("LESSON-RULE-07", solution.id() + " reasoning",
                        lesson.where(page.get().file(), 1), "the page gives no reasoning under \"" + label
                                + "\". Add a Reasoning path heading or a paragraph that starts with **Reasoning.**."));
            }
            if (testsOf(lesson.solutions(), solution.id()).isEmpty()) {
                findings.add(finding("LESSON-RULE-07", solution.id() + " solution-test",
                        lesson.whereItem(solution.id()), "no test in the solutions folder carries @Lesson(\""
                                + solution.id() + "\"). Add the reference solution."));
            }
        }
        return findings;
    }

    private static List<Finding> takeaways(Lesson lesson) {
        // LESSON-RULE-08: a section headed with the takeaway item's label and 1 to 3 bullets.
        List<FrontMatter.Item> takeaways = lesson.front().items("takeaway");
        if (takeaways.isEmpty()) {
            return List.of(finding("LESSON-RULE-08", lesson.id() + " takeaways", lesson.whereItems(),
                    "the front-matter lists no takeaway item. Add the takeaways."));
        }
        List<Finding> findings = new ArrayList<>();
        for (FrontMatter.Item takeaway : takeaways) {
            Optional<Section> section = sectionOf(lesson, takeaway);
            if (section.isEmpty()) {
                findings.add(missingHeading("LESSON-RULE-08", lesson, takeaway, "takeaways"));
            } else if (section.get().bullets().isEmpty() || section.get().bullets().size() > MAX_TAKEAWAYS) {
                findings.add(finding("LESSON-RULE-08", takeaway.id() + " bullets",
                        lesson.where(section.get().heading().number()), "the takeaways have "
                                + section.get().bullets().size() + " bullets; give 1 to " + MAX_TAKEAWAYS + "."));
            }
        }
        return findings;
    }

    private static List<Finding> noBugNamedTooEarly(Lesson lesson, List<CatalogRow> catalog) {
        // LESSON-RULE-14: the front-matter counts bugs and never names one; a hidden ID in the catalog
        // describes nothing: <word>-<lesson number>-hidden-bug-<n>.
        List<Finding> findings = new ArrayList<>();
        for (FrontMatter.Item item : lesson.front().items()) {
            for (String key : List.of("visibleBugs", "hiddenBugs")) {
                JsonNode count = item.values().path(key);
                if (!count.isMissingNode() && !(count.isIntegralNumber() && count.intValue() >= 0)) {
                    findings.add(finding("LESSON-RULE-14", item.id() + " " + key, lesson.whereItem(item.id()),
                            key + " must be a count, such as 3. Count the bugs; never list them."));
                }
            }
            for (String value : textValues(item.values())) {
                if (BUG_ID.matcher(value).matches()) {
                    findings.add(finding("LESSON-RULE-14", item.id() + " " + value,
                            lesson.where(lesson.front().lineOf(value)), "the front-matter names the bug "
                                    + value + ". Give counts only, so no bug is named before the learner's run."));
                }
            }
        }
        String hiddenMiddle = "-" + lesson.number() + "-hidden-bug-";
        for (CatalogRow row : catalog) {
            boolean ofThisLesson = row.item().startsWith(lesson.id() + "/") && row.item().split("/").length == 3;
            if (row.hidden() && ofThisLesson && !row.bug().matches("[a-z]+" + hiddenMiddle + "[1-9][0-9]*")) {
                String expected = row.bug().split("-")[0] + hiddenMiddle + "<n>";
                findings.add(finding("LESSON-RULE-14", row.item() + " " + row.bug(),
                        "authoring/planted-bug-catalog.md line " + row.line(), "the hidden bug "
                                + row.bug() + " has an ID that describes it. Name it " + expected + "."));
            }
        }
        return findings;
    }

    private static List<Finding> kindOfBugTitle(Lesson lesson) {
        // LESSON-RULE-09, first half: the front-matter title names the kind of bug.
        if (lesson.front().text("title").filter(title -> !title.isBlank()).isPresent()) {
            return List.of();
        }
        return List.of(finding("LESSON-RULE-09", lesson.id() + " title", lesson.where(1),
                "the front-matter has no title. Name the kind of bug in plain words."));
    }

    private static List<Finding> toolSkills(Lesson lesson) {
        // LESSON-RULE-09, second half: front-matter uses, and a "You will use:" line right under the title.
        List<Finding> findings = new ArrayList<>();
        JsonNode uses = lesson.front().node("uses");
        if (uses.isString() ? uses.stringValue().isBlank() : !uses.isArray() || uses.isEmpty()) {
            findings.add(finding("LESSON-RULE-09", lesson.id() + " uses", lesson.where(1),
                    "the front-matter has no uses. List the tool skills the lesson needs."));
        }
        Optional<LessonPage.Line> title = lesson.page().title();
        Optional<LessonPage.Line> next = title.flatMap(titleLine -> lesson.page().lines().stream()
                .filter(line -> line.number() > titleLine.number() && line.kind() != LessonPage.Kind.BLANK)
                .findFirst());
        if (next.filter(line -> line.text().startsWith("You will use:")).isEmpty()) {
            int line = title.map(LessonPage.Line::number).orElse(1);
            findings.add(finding("LESSON-RULE-09", lesson.id() + " uses-line", lesson.where(line),
                    "no line that starts with \"You will use:\" follows the title. Add it under the title."));
        }
        return findings;
    }

    private static List<Finding> realIncident(Lesson lesson) {
        // LESSON-RULE-10: one real-incident section before the objectives, at most 120 words; case has a source link
        // and a checked date.
        List<Finding> findings = new ArrayList<>();
        JsonNode sourced = lesson.front().node("case");
        boolean linked = FrontMatter.scalar(sourced.path("source")).filter(WEB_LINK.asMatchPredicate()).isPresent();
        boolean dated = FrontMatter.scalar(sourced.path("checked")).filter(ISO_DATE.asMatchPredicate()).isPresent();
        if (!linked || !dated) {
            findings.add(finding("LESSON-RULE-10", lesson.id() + " case", lesson.where(lesson.front().lineOf("case:")),
                    "the front-matter case needs a source link and a checked date such as 2026-11-29. Add the "
                            + "one that is missing."));
        }
        List<FrontMatter.Item> cases = lesson.front().items("real-incident");
        if (cases.size() != 1) {
            findings.add(finding("LESSON-RULE-10", lesson.id() + " real-incident", lesson.whereItems(),
                    "the front-matter lists " + cases.size() + " real-incident items. A lesson opens with exactly "
                            + "one real incident."));
            return findings;
        }
        FrontMatter.Item incident = cases.getFirst();
        Optional<Section> section = sectionOf(lesson, incident);
        Optional<Section> objectives = lesson.page().section("Objectives");
        if (section.isEmpty()) {
            findings.add(missingHeading("LESSON-RULE-10", lesson, incident, "real incident"));
        } else if (objectives.isPresent() && section.get().heading().number() > objectives.get().heading().number()) {
            findings.add(finding("LESSON-RULE-10", incident.id() + " position",
                    lesson.where(section.get().heading().number()),
                    "the real incident comes after the objectives. Move it before them."));
        } else if (section.get().proseWords() > CASE_WORDS) {
            findings.add(finding("LESSON-RULE-10", incident.id() + " words",
                    lesson.where(section.get().heading().number()),
                    "the real incident has " + section.get().proseWords() + " words; the limit is " + CASE_WORDS
                            + ". Keep the facts and cut the rest."));
        }
        return findings;
    }

    private static List<Finding> prediction(Lesson lesson) {
        // LESSON-RULE-11: the heading right before each exercise's heading is a prediction's heading, and the
        // scaffold's prediction block is "// Prediction for lesson <lesson number>:" then "// 1.", "// 2.", "// 3."
        // before the TODO. A learner who writes a prediction on a numbered line keeps the block valid.
        List<FrontMatter.Item> predictions = lesson.front().items("prediction");
        String blockStart = "// Prediction for lesson " + lesson.number() + ":";
        List<Finding> findings = new ArrayList<>();
        for (FrontMatter.Item exercise : scaffolded(lesson)) {
            Optional<LessonPage.Line> before = sectionOf(lesson, exercise)
                    .flatMap(section -> lesson.page().headingBefore(section.heading()));
            if (before.filter(headingAbove -> predictions.stream()
                            .anyMatch(prediction -> headingAbove.isHeadingLabeled(labelOf(lesson, prediction))))
                    .isEmpty()) {
                String heading = predictions.size() > 1 ? "## Prediction <n>" : "## Prediction";
                findings.add(finding("LESSON-RULE-11", exercise.id() + " prediction-section",
                        lesson.whereItem(exercise.id()), "no prediction heading comes right before the heading \""
                                + labelOf(lesson, exercise) + "\". Write \"" + heading + "\" right above it."));
            }
            if (testsOf(lesson.tests(), exercise.id()).stream()
                    .noneMatch(scaffold -> hasPredictionBlock(scaffold, blockStart))) {
                findings.add(finding("LESSON-RULE-11", exercise.id() + " prediction-block",
                        lesson.whereItem(exercise.id()), "the scaffold has no prediction block before its TODO: "
                                + "the line " + blockStart + " then the three lines // 1., // 2. and // 3.. "
                                + "Add it."));
            }
        }
        return findings;
    }

    private static List<Finding> diagnosis(Lesson lesson) {
        // LESSON-RULE-12: a red-test item after the exercise it borrows from, with a test annotated
        // @GradedAgainstBugs(of = "<that exercise>").
        List<FrontMatter.Item> redTests = lesson.front().items("red-test");
        if (redTests.isEmpty()) {
            return List.of(finding("LESSON-RULE-12", lesson.id() + " red-test", lesson.whereItems(),
                    "the front-matter lists no red-test item. Add the red test."));
        }
        List<FrontMatter.Item> exercises = lesson.front().items("exercise");
        List<Finding> findings = new ArrayList<>();
        for (FrontMatter.Item redTest : redTests) {
            Optional<FrontMatter.Item> exercise = exercises.stream()
                    .filter(candidate -> redTest.of().filter(candidate.id()::equals).isPresent())
                    .findFirst();
            if (exercise.isEmpty()) {
                findings.add(finding("LESSON-RULE-12", redTest.id() + " of", lesson.whereItem(redTest.id()),
                        "the red-test item's of names no exercise of this lesson. Set of to the exercise "
                                + "item it borrows from."));
                continue;
            }
            Optional<Section> section = sectionOf(lesson, redTest);
            Optional<Section> exerciseSection = sectionOf(lesson, exercise.get());
            if (section.isEmpty()) {
                findings.add(missingHeading("LESSON-RULE-12", lesson, redTest, "red test"));
            } else if (exerciseSection.isPresent()
                    && section.get().heading().number() < exerciseSection.get().heading().number()) {
                findings.add(finding("LESSON-RULE-12", redTest.id() + " position",
                        lesson.where(section.get().heading().number()), "the red test comes before the "
                                + "heading \"" + labelOf(lesson, exercise.get()) + "\". Move it after the exercise."));
            }
            List<TestSource.Method> tests = testsOf(lesson.tests(), redTest.id());
            if (tests.stream().noneMatch(test -> test.gradedOf().equals(redTest.of()))) {
                findings.add(finding("LESSON-RULE-12", redTest.id() + " test", lesson.whereItem(redTest.id()),
                        "no test in the code folder carries @Lesson(\"" + redTest.id()
                                + "\") and @GradedAgainstBugs(of = \"" + exercise.get().id()
                                + "\"). Add the red test the learner repairs."));
            }
        }
        return findings;
    }

    private static List<Finding> claim(Lesson lesson) {
        // LESSON-RULE-13: the front-matter claim is one sentence that starts with "I can", and the same sentence
        // closes the lesson: it is the last paragraph before Resources.
        List<Finding> findings = new ArrayList<>();
        String claim = lesson.front().text("claim").orElse("").strip();
        if (!CLAIM.matcher(claim).matches()) {
            findings.add(finding("LESSON-RULE-13", lesson.id() + " claim",
                    lesson.where(lesson.front().lineOf("claim:")), "the claim must be one sentence that starts "
                            + "with \"I can\" and ends with a period. Rewrite it."));
        }
        List<LessonPage.Unit> units = lesson.page().proseUnits();
        boolean closes = !units.isEmpty() && units.getLast().text().strip().equals(claim);
        if (!claim.isEmpty() && !closes) {
            int line = units.isEmpty() ? 1 : units.getLast().first().number();
            findings.add(finding("LESSON-RULE-13", lesson.id() + " claim-close", lesson.where(line),
                    "the lesson does not close with its claim. Put the claim, word for word, as the last "
                            + "paragraph before Resources."));
        }
        return findings;
    }

    private static List<Finding> shortSentences(Lesson lesson) {
        // LESSON-RULE-15: no prose sentence longer than 25 words, on the lesson page and the solution pages it
        // links. Prose leaves out front-matter, headings, code, tables, block quotes and the Resources list.
        List<Finding> findings = new ArrayList<>();
        for (LessonPage page : lesson.pages()) {
            for (LessonPage.Unit unit : page.proseUnits()) {
                int longest = SENTENCE_END.splitAsStream(LessonPage.withoutMarkup(unit.text()))
                        .mapToInt(LessonPage::words).max().orElse(0);
                if (longest > SENTENCE_WORDS) {
                    findings.add(finding("LESSON-RULE-15", lesson.id() + " " + lesson.pathOf(page.file()) + ":"
                                    + unit.first().number(), lesson.where(page.file(), unit.first().number()),
                            "a sentence has " + longest + " words; the limit is " + SENTENCE_WORDS + ". Split it."));
                }
            }
        }
        return findings;
    }

    private List<Finding> noPressure(Lesson lesson) {
        // LESSON-RULE-16: no phrase of the pressure list: guilt, fear of missing out, shame, countdowns, fake
        // social proof, streak or loss language, reward mechanics.
        return phrases(lesson, "LESSON-RULE-16", pressure,
                " puts pressure on the learner. Say what the lesson offers instead.");
    }

    private List<Finding> praiseTheCatch(Lesson lesson) {
        // LESSON-RULE-17: no phrase of the person list, which praises or blames the learner as a person.
        return phrases(lesson, "LESSON-RULE-17", person,
                " judges the person. Name what the test caught or missed instead.");
    }

    private static List<Finding> phrases(Lesson lesson, String rule, BannedPhrases list, String why) {
        List<Finding> findings = new ArrayList<>();
        for (Passage passage : readable(lesson)) {
            for (String phrase : list.foundIn(passage.text())) {
                findings.add(finding(rule, lesson.id() + " " + phrase.replace(' ', '-'), passage.where(),
                        "the phrase \"" + phrase + "\"" + why));
            }
        }
        return findings;
    }

    /** A piece of learner-facing text, code left out, and where it is. */
    private record Passage(String where, String text) {
    }

    private static List<Passage> readable(Lesson lesson) {
        // What a learner reads: prose, headings, tables, quotes, and the front-matter title, uses and claim.
        List<Passage> passages = new ArrayList<>();
        for (String key : List.of("title", "uses", "claim")) {
            String where = lesson.where(lesson.front().lineOf(key + ":"));
            textValues(lesson.front().node(key)).forEach(text -> passages.add(new Passage(where, text)));
        }
        for (LessonPage page : lesson.pages()) {
            page.lines().stream().filter(LessonPage.Line::isReadable).forEach(line -> passages.add(
                    new Passage(lesson.where(page.file(), line.number()), LessonPage.withoutCode(line.text()))));
        }
        return List.copyOf(passages);
    }

    private static List<FrontMatter.Item> scaffolded(Lesson lesson) {
        // A final project item ships no scaffold.
        return lesson.front().items("exercise").stream().filter(exercise -> !exercise.finalProject()).toList();
    }

    private static List<TestSource.Method> testsOf(List<TestSource.Method> tests, String itemId) {
        return tests.stream().filter(test -> test.lesson().filter(itemId::equals).isPresent()).toList();
    }

    private static Optional<Section> sectionOf(Lesson lesson, FrontMatter.Item item) {
        return lesson.page().sectionLabeled(labelOf(lesson, item));
    }

    private static String labelOf(Lesson lesson, FrontMatter.Item item) {
        // The item's number follows the label only when the lesson lists more than one item of its kind.
        String label = LABELS.get(item.type());
        return lesson.front().items(item.type()).size() > 1 ? label + " " + numberOf(item) : label;
    }

    private static String numberOf(FrontMatter.Item item) {
        return item.id().substring(item.id().lastIndexOf('-') + 1);
    }

    private static Finding missingHeading(String rule, Lesson lesson, FrontMatter.Item item, String what) {
        String label = labelOf(lesson, item);
        return finding(rule, item.id() + " section", lesson.whereItem(item.id()), "no heading reads \"" + label
                + "\". Write the heading \"## " + label + "\" above the " + what + ".");
    }

    private static boolean givesReasoning(LessonPage page, String label) {
        // One page can hold several solutions, so the reasoning must come before the next "Solution n" heading.
        boolean named = false;
        for (LessonPage.Line line : page.lines()) {
            boolean heading = line.kind() == LessonPage.Kind.HEADING;
            if (line.isHeadingLabeled(label)) {
                named = true;
            } else if (named && heading && NUMBERED_SOLUTION.matcher(LessonPage.headingText(line)).matches()) {
                return false;
            } else if (named && (heading && line.text().contains("Reasoning path")
                    || line.text().startsWith("**Reasoning.**"))) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasPredictionBlock(TestSource.Method scaffold, String blockStart) {
        List<String> comments = scaffold.body().stream().map(TestSource.Line::comment).toList();
        int end = IntStream.range(0, comments.size())
                .filter(index -> comments.get(index).startsWith("// TODO")).findFirst()
                .orElse(comments.size());
        for (int index = 0; index < end; index++) {
            if (comments.get(index).startsWith(blockStart)) {
                int first = index + 1;
                while (first < end && comments.get(first).startsWith("//")
                        && !isPredictionLine(comments.get(first), PREDICTION_LINES.getFirst())) {
                    first++;
                }
                int start = first;
                return start + PREDICTION_LINES.size() <= end
                        && IntStream.range(0, PREDICTION_LINES.size())
                                .allMatch(position -> isPredictionLine(comments.get(start + position),
                                        PREDICTION_LINES.get(position)));
            }
        }
        return false;
    }

    private static boolean isPredictionLine(String comment, String numbered) {
        return comment.equals(numbered) || comment.startsWith(numbered + " ");
    }

    private static List<String> textValues(JsonNode node) {
        List<String> texts = new ArrayList<>();
        if (node.isString()) {
            texts.add(node.stringValue());
        }
        for (JsonNode child : node) {
            texts.addAll(textValues(child));
        }
        return texts;
    }

    /** The bug rows of the course's catalog: a table row whose first cell is a bug ID in backticks. */
    static List<CatalogRow> catalog(Path course) {
        Path file = course.resolve("authoring/planted-bug-catalog.md");
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        List<String> lines = DocsChecker.lines(file);
        List<CatalogRow> rows = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            List<String> cells = DocsChecker.cells(lines.get(index));
            if (lines.get(index).startsWith("| `") && cells.size() >= 7) {
                rows.add(new CatalogRow(unquoted(cells.get(0)), unquoted(cells.get(1)), cells.getLast().equals("yes"),
                        index + 1));
            }
        }
        return List.copyOf(rows);
    }

    private static String unquoted(String cell) {
        return cell.replace("`", "").strip();
    }

    private Lesson lesson(Path file) {
        FrontMatter front = FrontMatter.read(file);
        LessonPage page = LessonPage.read(file);
        String code = front.text("code").orElse("");
        List<TestSource.Method> tests = code.isEmpty() ? List.of() : TestSource.methods(course.resolve(code));
        List<TestSource.Method> solutions = code.isEmpty() ? List.of()
                : TestSource.methods(course.resolve(code.replaceFirst("^src/test/java/", "src/solutions/java/")));
        return new Lesson(course, file, front, page, tests, solutions, solutionPages(file, page));
    }

    private static List<LessonPage> solutionPages(Path lesson, LessonPage page) {
        return page.links().stream()
                .filter(link -> link.startsWith("../solutions/") && link.endsWith(".md"))
                .map(link -> lesson.getParent().resolve(link).normalize())
                .filter(Files::isRegularFile)
                .map(LessonPage::read)
                .toList();
    }

    private List<Path> lessonFiles() {
        try (Stream<Path> files = Files.list(course.resolve("lessons"))) {
            return files.filter(file -> file.getFileName().toString().endsWith(".md")).sorted().toList();
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot list the lessons of " + course, unreadable);
        }
    }

    private static boolean matches(Ledger.Entry entry, Finding finding) {
        return entry.word(0).equals(finding.rule()) && (entry.word(1) + " " + entry.word(2)).equals(finding.key());
    }

    private static Finding finding(String rule, String key, String where, String message) {
        return new Finding(rule, key, where + ": " + message);
    }
}

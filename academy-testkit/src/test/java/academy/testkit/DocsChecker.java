package academy.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a repository as data and applies the documentation checks of
 * docs/testing/test-architecture.md#documentation-checks and the four traceability rules of
 * docs/testing/traceability-matrix.md#how-this-matrix-is-verified. Each method returns
 * findings; an empty list means the check passes.
 */
final class DocsChecker {

    record Finding(String rule, String key, String message) {
        @Override
        public String toString() {
            return rule + " " + key + ": " + message;
        }
    }

    /** A test condition ID defined in a spec, with the text of its automation column. */
    record Definition(String id, String file, String automatedIn) {
    }

    /** Things a matrix or spec cell says a test lives in. */
    record Artifacts(Set<String> javaClasses, Set<String> tsFiles, Set<String> jobs) {
        boolean isEmpty() {
            return javaClasses.isEmpty() && tsFiles.isEmpty() && jobs.isEmpty();
        }
    }

    static final String ID = "(?:TEST-CONDITION-[A-Z]+-\\d{2}|PERFORMANCE-\\d{2}|SECURITY-\\d{2}|ACCESSIBILITY-\\d{2}"
            + "|COMPATIBILITY-\\d{2}|CHARTER-\\d{2}|JOURNEY-\\d{2})";
    static final Pattern ID_PATTERN = Pattern.compile("\\b(" + ID + ")\\b");
    static final Pattern RANGE = Pattern.compile("\\b(" + ID + ") to (" + ID + ")\\b");
    static final Pattern DEFINING_ROW = Pattern.compile("^\\|\\s*(" + ID + ")\\s*\\|");
    static final Pattern DEFINING_HEADING = Pattern.compile("^#{1,6}\\s+(" + ID + ")\\b");
    static final Pattern VERSION_LINE = Pattern.compile("Version\\s+\\S+.*last reviewed\\s+\\d{4}-\\d{2}-\\d{2}");
    static final Pattern TEST_CASE = Pattern.compile("@TestCase\\(\\s*(?:value\\s*=\\s*)?\"([^\"]+)\"\\s*\\)");
    static final Pattern JOB = Pattern.compile("`([a-z][a-z0-9-]*)`\\s*/\\s*`([a-z][a-z0-9-]*)`");
    static final Pattern HELPER_IN_FILE = Pattern.compile("`[A-Za-z0-9]+` in (`[^`]+`)");
    static final Pattern BACKTICKED = Pattern.compile("`([^`]+)`");
    static final Pattern JAVA_CLASS = Pattern.compile("[A-Z][A-Za-z0-9]+");
    static final Pattern TS_FILE = Pattern.compile("[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.(?:test|spec)\\.tsx?");
    static final Pattern MATRIX_ROW =
            Pattern.compile("^\\|\\s*(?:PRODUCT|FUNCTIONAL-REQUIREMENT|NON-FUNCTIONAL-REQUIREMENT)-\\d+\\s*\\|");
    static final Pattern MUST_ROW =
            Pattern.compile("^\\|\\s*(FUNCTIONAL-REQUIREMENT-\\d+)\\s*\\|.*\\|\\s*Must\\s*\\|\\s*$");
    static final Pattern STEP = Pattern.compile("S(\\d{2})[a-z]?");
    static final String ARCHUNIT_RATCHET = "ratchet:academy-core-archunit-failOnEmptyShould";
    static final String ARCHUNIT_PROPERTIES = "academy-core/src/test/resources/archunit.properties";
    /**
     * The last build step whose work is merged. A ledger entry must name a later step, so nothing
     * assigned to this step or an earlier one can come back. Raised by each step that empties its
     * own ledger section (S06: academy-core; S07: academy-junit listener; S08: academy-server;
     * S09: one command, no ledger entries of its own).
     */
    static final int CURRENT_STEP = 9;

    private final Path root;
    private final Ledger pending;
    private final Ledger knownGaps;
    private final List<Path> files;

    DocsChecker(Path root, Ledger pending, Ledger knownGaps) {
        this.root = root;
        this.pending = pending;
        this.knownGaps = knownGaps;
        this.files = repositoryFiles(root);
    }

    // ---------------------------------------------------------------- inputs

    Path matrix() {
        return root.resolve("docs/testing/traceability-matrix.md");
    }

    List<Path> testingDocs() {
        return files.stream()
                .filter(file -> rel(file).startsWith("docs/testing/") && rel(file).endsWith(".md"))
                .toList();
    }

    /** IDs defined by a spec: the first cell of a table row, or a heading. */
    Map<String, Definition> definitions() {
        Map<String, Definition> defined = new LinkedHashMap<>();
        for (Path doc : testingDocs()) {
            String name = doc.getFileName().toString();
            if (doc.equals(matrix()) || name.endsWith("-template.md")) {
                continue;
            }
            int automationColumn = -1;
            for (String line : lines(doc)) {
                if (line.startsWith("|")) {
                    List<String> cells = cells(line);
                    if (cells.stream().anyMatch(cell -> cell.equals("ID"))) {
                        automationColumn = automationColumn(cells);
                    }
                    Matcher row = DEFINING_ROW.matcher(line);
                    if (row.find()) {
                        String auto = automationColumn >= 0 && automationColumn < cells.size() ? cells.get(automationColumn) : "";
                        defined.putIfAbsent(row.group(1), new Definition(row.group(1), rel(doc), auto));
                    }
                } else {
                    automationColumn = -1;
                    Matcher heading = DEFINING_HEADING.matcher(line);
                    if (heading.find()) {
                        defined.putIfAbsent(heading.group(1), new Definition(heading.group(1), rel(doc), ""));
                    }
                }
            }
        }
        return defined;
    }

    /** Every ID the traceability matrix mentions, with "X to Y" ranges expanded. */
    Set<String> citedIds() {
        String text = String.join("\n", lines(matrix()));
        Set<String> cited = new TreeSet<>(expandRanges(text));
        Matcher id = ID_PATTERN.matcher(text);
        while (id.find()) {
            cited.add(id.group(1));
        }
        return cited;
    }

    static Set<String> expandRanges(String text) {
        Set<String> ids = new TreeSet<>();
        Matcher range = RANGE.matcher(text);
        while (range.find()) {
            String from = range.group(1);
            String to = range.group(2);
            String prefix = from.substring(0, from.lastIndexOf('-'));
            if (!prefix.equals(to.substring(0, to.lastIndexOf('-')))) {
                continue;
            }
            int first = Integer.parseInt(from.substring(from.lastIndexOf('-') + 1));
            int last = Integer.parseInt(to.substring(to.lastIndexOf('-') + 1));
            for (int number = first; number <= last; number++) {
                ids.add("%s-%02d".formatted(prefix, number));
            }
        }
        return ids;
    }

    /** Rows of the matrix's forward table, by requirement ID. */
    Map<String, List<String>> matrixRows() {
        Map<String, List<String>> rows = new LinkedHashMap<>();
        for (String line : lines(matrix())) {
            if (MATRIX_ROW.matcher(line).find()) {
                List<String> cells = cells(line);
                rows.put(cells.get(0), cells);
            }
        }
        return rows;
    }

    /** Java test IDs used in {@code @TestCase} anywhere in the repository's Java sources. */
    Set<String> testCaseIds() {
        Set<String> used = new TreeSet<>();
        for (Path file : files) {
            if (rel(file).endsWith(".java")) {
                Matcher testCase = TEST_CASE.matcher(withoutComments(String.join("\n", lines(file))));
                while (testCase.find()) {
                    used.add(testCase.group(1));
                }
            }
        }
        return used;
    }

    /** IDs that start a TypeScript test or describe title in *.test.ts(x) or *.spec.ts files. */
    Set<String> typeScriptTitleIds() {
        Set<String> used = new TreeSet<>();
        Pattern title = Pattern.compile("\\b(?:test|it|describe)\\(\\s*['\"`](" + ID + ")\\b");
        for (Path file : files) {
            if (TS_FILE.matcher(file.getFileName().toString()).matches()) {
                Matcher titled = title.matcher(String.join("\n", lines(file)));
                while (titled.find()) {
                    used.add(titled.group(1));
                }
            }
        }
        return used;
    }

    /** Java source without block and line comments, so examples in Javadoc do not count as usages. */
    static String withoutComments(String source) {
        return source.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("//[^\n]*", " ");
    }

    static Artifacts artifacts(String cell) {
        Set<String> jobs = new LinkedHashSet<>();
        Matcher job = JOB.matcher(cell);
        while (job.find()) {
            jobs.add(job.group(1) + "/" + job.group(2));
        }
        String rest = JOB.matcher(cell).replaceAll(" ");
        rest = HELPER_IN_FILE.matcher(rest).replaceAll("$1");
        Set<String> java = new LinkedHashSet<>();
        Set<String> ts = new LinkedHashSet<>();
        Matcher token = BACKTICKED.matcher(rest);
        while (token.find()) {
            String name = token.group(1).strip();
            if (TS_FILE.matcher(name).matches()) {
                ts.add(name);
            } else if (JAVA_CLASS.matcher(name).matches()) {
                java.add(name);
            }
        }
        return new Artifacts(java, ts, jobs);
    }

    // ---------------------------------------------------------------- rule 1

    /** Rule 1: every cited ID is defined by a spec, and every defined ID is cited. Known gaps excepted. */
    List<Finding> rule1() {
        Map<String, Definition> defined = definitions();
        Set<String> cited = citedIds();
        List<Finding> findings = new ArrayList<>();
        for (String id : cited) {
            if (!defined.containsKey(id)) {
                findings.add(new Finding("rule1", id,
                        "cited in traceability-matrix.md but no spec under docs/testing defines it in a table row or heading"));
            }
        }
        for (Definition definition : defined.values()) {
            if (!cited.contains(definition.id())) {
                findings.add(new Finding("rule1", definition.id(),
                        "defined in " + definition.file() + " but traceability-matrix.md never cites it"));
            }
        }
        return withoutKnownGaps(findings);
    }

    // ---------------------------------------------------------------- rule 2

    /** Rule 2: every Must requirement of technical design section 3 has a test condition in the matrix. */
    List<Finding> rule2() {
        Map<String, List<String>> rows = matrixRows();
        List<Finding> findings = new ArrayList<>();
        for (String requirement : mustRequirements()) {
            List<String> row = rows.get(requirement);
            if (row == null) {
                findings.add(new Finding("rule2", requirement, "Must requirement in technical-design.md section 3 has no row in traceability-matrix.md"));
            } else if (row.size() < 4 || !ID_PATTERN.matcher(row.get(3)).find()) {
                findings.add(new Finding("rule2", requirement, "Must requirement has no automated test condition in traceability-matrix.md"));
            }
        }
        return withoutKnownGaps(findings);
    }

    List<String> mustRequirements() {
        List<String> must = new ArrayList<>();
        boolean inSection3 = false;
        for (String line : lines(root.resolve("docs/design/technical-design.md"))) {
            if (line.startsWith("## ")) {
                inSection3 = line.startsWith("## 3.");
            } else if (inSection3) {
                Matcher mustRow = MUST_ROW.matcher(line);
                if (mustRow.find()) {
                    must.add(mustRow.group(1));
                }
            }
        }
        return must;
    }

    // ---------------------------------------------------------------- rule 3

    /** Rule 3: every class, spec file or workflow job named in the matrix's "Automated in" exists, unless pending. */
    List<Finding> rule3() {
        List<Finding> findings = new ArrayList<>();
        for (String key : matrixArtifactKeys()) {
            if (!artifactExists(key) && !pending.hasKey(key)) {
                findings.add(new Finding("rule3", key, "named in traceability-matrix.md \"Automated in\" but does not exist and is not in the pending ledger"));
            }
        }
        return findings;
    }

    Set<String> matrixArtifactKeys() {
        Set<String> keys = new TreeSet<>();
        for (List<String> row : matrixRows().values()) {
            if (row.size() > 4) {
                Artifacts named = artifacts(row.get(4));
                keys.addAll(named.javaClasses());
                keys.addAll(named.tsFiles());
                keys.addAll(named.jobs());
            }
        }
        return keys;
    }

    boolean artifactExists(String key) {
        if (key.contains("/")) {
            String workflow = key.substring(0, key.indexOf('/'));
            String job = key.substring(key.indexOf('/') + 1);
            for (String ext : List.of(".yml", ".yaml")) {
                Path wf = root.resolve(".github/workflows/" + workflow + ext);
                if (Files.exists(wf)
                        && lines(wf).stream().anyMatch(line -> line.matches("^  " + Pattern.quote(job) + ":\\s*$"))) {
                    return true;
                }
            }
            return false;
        }
        String fileName = TS_FILE.matcher(key).matches() ? key : key + ".java";
        return files.stream().anyMatch(file -> file.getFileName().toString().equals(fileName));
    }

    // ---------------------------------------------------------------- rule 4

    /**
     * Rule 4: every automated test condition (its spec row names a Java test class or a
     * TypeScript test file) is used in a test's display name: {@code @TestCase("ID")} in Java,
     * the start of a test title in TypeScript. Unless pending. Also: every {@code @TestCase}
     * value is a defined ID.
     */
    List<Finding> rule4() {
        Map<String, Definition> defined = definitions();
        Set<String> java = testCaseIds();
        Set<String> ts = typeScriptTitleIds();
        List<Finding> findings = new ArrayList<>();
        for (Definition definition : defined.values()) {
            Artifacts named = artifacts(definition.automatedIn());
            boolean automated = !named.javaClasses().isEmpty() || !named.tsFiles().isEmpty();
            boolean used = java.contains(definition.id()) || ts.contains(definition.id());
            if (automated && !used && !pending.hasKey(definition.id())) {
                findings.add(new Finding("rule4", definition.id(), "automated in " + definition.automatedIn()
                        + " but no test carries it in its display name and it is not in the pending ledger"));
            }
        }
        Set<String> cited = citedIds();
        for (String id : java) {
            if (!defined.containsKey(id) && !cited.contains(id)) {
                findings.add(new Finding("rule4", id, "used in @TestCase but no document defines it"));
            }
        }
        return findings;
    }

    // ---------------------------------------------------------------- version lines

    /** Every testing document carries a "Version ... last reviewed" line. */
    List<Finding> versionLines() {
        List<Finding> findings = new ArrayList<>();
        for (Path doc : testingDocs()) {
            if (lines(doc).stream().noneMatch(line -> VERSION_LINE.matcher(line).find())) {
                findings.add(new Finding("version", rel(doc), "has no \"Version ... last reviewed\" line"));
            }
        }
        return findings;
    }

    // ---------------------------------------------------------------- ledgers

    /**
     * The pending ledger only shrinks: an entry that is implemented fails, as does an entry that
     * names nothing the documents define, names a step that is not after {@link #CURRENT_STEP}, or repeats.
     */
    List<Finding> pendingLedger() {
        Map<String, Definition> defined = definitions();
        Set<String> cited = citedIds();
        Set<String> knownArtifacts = new TreeSet<>(matrixArtifactKeys());
        for (Definition definition : defined.values()) {
            Artifacts named = artifacts(definition.automatedIn());
            knownArtifacts.addAll(named.javaClasses());
            knownArtifacts.addAll(named.tsFiles());
            knownArtifacts.addAll(named.jobs());
        }
        Set<String> java = testCaseIds();
        Set<String> ts = typeScriptTitleIds();
        Set<String> seen = new TreeSet<>();
        List<Finding> findings = new ArrayList<>();
        for (Ledger.Entry entry : pending.entries()) {
            String key = entry.word(0);
            String where = "pending-test-ids.txt line " + entry.line();
            if (!seen.add(key)) {
                findings.add(new Finding("ledger", key, where + ": duplicate entry"));
            }
            Matcher step = STEP.matcher(entry.word(1));
            if (!step.matches() || Integer.parseInt(step.group(1)) <= CURRENT_STEP) {
                findings.add(new Finding("ledger", key, where + ": needs a step after S%02d, found \"%s\""
                        .formatted(CURRENT_STEP, entry.word(1))));
            }
            boolean isId = ID_PATTERN.matcher(key).matches();
            if (key.equals(ARCHUNIT_RATCHET)) {
                if (!archUnitAllowsEmptyRules()) {
                    findings.add(new Finding("ratchet", key, where + ": " + ARCHUNIT_PROPERTIES
                            + " no longer allows empty rules, so this entry is implemented: remove it"));
                }
            } else if (isId) {
                if (!defined.containsKey(key) && !cited.contains(key)) {
                    findings.add(new Finding("ledger", key, where + ": no document defines this test ID"));
                } else if (java.contains(key) || ts.contains(key)) {
                    findings.add(new Finding("ratchet", key, where + ": a test now carries this ID, so it is implemented: remove the entry"));
                }
            } else if (!knownArtifacts.contains(key)) {
                findings.add(new Finding("ledger", key, where + ": no document names this class, file or workflow job"));
            } else if (artifactExists(key)) {
                findings.add(new Finding("ratchet", key, where + ": it exists now, so it is implemented: remove the entry"));
            }
        }
        return findings;
    }

    boolean archUnitAllowsEmptyRules() {
        Path props = root.resolve(ARCHUNIT_PROPERTIES);
        return Files.exists(props)
                && lines(props).stream().anyMatch(line -> line.strip().equals("archRule.failOnEmptyShould=false"));
    }

    /** A known document gap that is no longer a gap fails, so that ledger only shrinks too. */
    List<Finding> staleKnownGaps() {
        List<Finding> raw = new ArrayList<>();
        raw.addAll(rawRule1());
        raw.addAll(rawRule2());
        List<Finding> findings = new ArrayList<>();
        for (Ledger.Entry entry : knownGaps.entries()) {
            boolean stillAGap = raw.stream()
                    .anyMatch(finding -> finding.rule().equals(entry.word(0)) && finding.key().equals(entry.word(1)));
            if (!stillAGap) {
                findings.add(new Finding("known-gap", entry.word(1), "known-doc-gaps.txt line " + entry.line()
                        + ": " + entry.word(0) + " no longer reports this, so the gap is fixed: remove the entry"));
            }
        }
        return findings;
    }

    private List<Finding> rawRule1() {
        DocsChecker unfiltered = new DocsChecker(root, pending, Ledger.empty());
        return unfiltered.rule1();
    }

    private List<Finding> rawRule2() {
        DocsChecker unfiltered = new DocsChecker(root, pending, Ledger.empty());
        return unfiltered.rule2();
    }

    private List<Finding> withoutKnownGaps(List<Finding> findings) {
        return findings.stream()
                .filter(finding -> knownGaps.entries().stream()
                        .noneMatch(entry -> entry.word(0).equals(finding.rule()) && entry.word(1).equals(finding.key())))
                .toList();
    }

    /** Every check together. */
    List<Finding> all() {
        List<Finding> all = new ArrayList<>();
        all.addAll(rule1());
        all.addAll(rule2());
        all.addAll(rule3());
        all.addAll(rule4());
        all.addAll(versionLines());
        all.addAll(pendingLedger());
        all.addAll(staleKnownGaps());
        return all;
    }

    // ---------------------------------------------------------------- helpers

    static int automationColumn(List<String> header) {
        int method = -1;
        for (int column = 0; column < header.size(); column++) {
            if (header.get(column).startsWith("Automated in")) {
                return column;
            }
            if (header.get(column).equals("Method")) {
                method = column;
            }
        }
        return method;
    }

    static List<String> cells(String line) {
        String trimmed = line.strip();
        if (trimmed.startsWith("|")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.endsWith("|")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        List<String> cells = new ArrayList<>();
        for (String cell : trimmed.split("\\|", -1)) {
            cells.add(cell.strip());
        }
        return cells;
    }

    String rel(Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }

    static List<String> lines(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read " + file, unreadable);
        }
    }

    /**
     * Files of the repository, without build output, VCS data, node_modules, the docs fixtures and
     * any nested clone: a folder below the root with its own .git holds another repository's files.
     */
    static List<Path> repositoryFiles(Path root) {
        RepositoryWalk walk = new RepositoryWalk(root);
        try {
            Files.walkFileTree(root, walk);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
        return walk.found.stream().sorted().toList();
    }

    private static final class RepositoryWalk extends SimpleFileVisitor<Path> {

        private final Path root;
        private final List<Path> found = new ArrayList<>();

        RepositoryWalk(Path root) {
            this.root = root;
        }

        @Override
        public FileVisitResult preVisitDirectory(Path folder, BasicFileAttributes attributes) {
            boolean nestedClone = !folder.equals(root) && Files.exists(folder.resolve(".git"));
            return nestedClone ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
            if (Files.isRegularFile(file) && isRepositoryFile(root.relativize(file).toString().replace('\\', '/'))) {
                found.add(file);
            }
            return FileVisitResult.CONTINUE;
        }

        private static boolean isRepositoryFile(String relative) {
            return !relative.startsWith(".git/") && !relative.contains("/target/") && !relative.startsWith("target/")
                    && !relative.contains("node_modules/") && !relative.contains("src/test/resources/docs-fixtures/");
        }
    }
}

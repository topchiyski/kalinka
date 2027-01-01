package academy.testkit.naming;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds short forms we coined in the public files, so names and text stay whole words.
 * <ul>
 *   <li>File and folder names and Java identifiers are split into words, and each word is checked
 *       against the old forms.</li>
 *   <li>Prose (Markdown text and code spans, Java comments, YAML) gets the old forms and the acronym
 *       gate: a run of two or more capitals passes only if the keep list or the capital words have
 *       it. A constant's words are never read as acronyms.</li>
 *   <li>Fenced Markdown blocks, Java string literals and every other text file get the old forms
 *       only.</li>
 *   <li>Every file and name also gets the old terms of the word list ({@link OldTerms}).</li>
 *   <li>Two things nobody writes by hand are not read: the folders a build or a test run fills, and the
 *       hash in an "integrity" value of a lockfile, whose letters are no words. The rest of that line
 *       is read.</li>
 * </ul>
 */
final class PlainNamesCheck {

    /** The breaking fixtures, with the old forms list: the only folder allowed to hold an old form. */
    static final String FIXTURES = "academy-testkit/src/test/resources/plain-names/fixtures/";

    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_]+");
    private static final Pattern JAVA_NAME = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");
    // One word of a name: a plural acronym (IDs), an acronym, digits allowed (E2E, API1), a word with
    // the digits after it (Lesson01), or a number.
    private static final Pattern WORD =
            Pattern.compile("[A-Z][A-Z0-9]*[A-Z]s(?![a-z])|[A-Z][A-Z0-9]*(?![a-z])|[A-Z]?[a-z]+[0-9]*|[0-9]+");
    private static final Pattern PLURAL_ACRONYM = Pattern.compile("[A-Z][A-Z0-9]*[A-Z]s");
    private static final Pattern CONSTANT = Pattern.compile("[A-Z][A-Z0-9]*(?:_[A-Z0-9]+)+|[A-Z][A-Z0-9]+");
    private static final Pattern PROSE_CONSTANT = Pattern.compile("[A-Z][A-Z0-9]*(?:_[A-Z0-9]+)+");
    private static final Pattern LINK_TARGET = Pattern.compile("\\]\\([^)]*\\)|<?https?://[^\\s)>]*>?");
    // The hash npm writes as the value of an "integrity" key; group 1 is the text before it, which is kept.
    private static final Pattern INTEGRITY_HASH =
            Pattern.compile("(\"integrity\"\\s*:\\s*\")sha(?:256|384|512)-[A-Za-z0-9+/]+={0,2}(?=\")");
    // The last three are Playwright's output folders, as browser-tests/.gitignore names them.
    private static final Set<String> SKIPPED_FOLDERS =
            Set.of(".git", "target", "node_modules", "test-results", "playwright-report", "blob-report");

    private final PlainNamesLists lists;
    private final OldTerms oldTerms;

    PlainNamesCheck(PlainNamesLists lists) {
        this.lists = lists;
        this.oldTerms = new OldTerms(lists.oldTerms());
    }

    /** Every finding in the public paths under the root, the fixtures folder left out. */
    List<Finding> findingsIn(Path root) {
        List<Finding> findings = new ArrayList<>();
        Set<String> namesChecked = new HashSet<>();
        for (Path file : publicFiles(root)) {
            String relative = relative(root, file);
            if (!relative.startsWith(FIXTURES)) {
                findings.addAll(findingsInFile(relative, file, namesChecked));
            }
        }
        return findings;
    }

    /** Every finding in the files under one folder, read whatever the folder is. */
    List<Finding> findingsInFolder(Path root, String folder) {
        List<Finding> findings = new ArrayList<>();
        Set<String> namesChecked = new HashSet<>();
        for (Path file : filesUnder(root, root.resolve(folder))) {
            findings.addAll(findingsInFile(relative(root, file), file, namesChecked));
        }
        return findings;
    }

    /** The words of a name or token, split at underscores and at camel case; digits stay with the word before. */
    static List<String> words(String token) {
        List<String> words = new ArrayList<>();
        for (String part : token.split("_")) {
            Matcher word = WORD.matcher(part);
            while (word.find()) {
                words.add(word.group());
            }
        }
        return words;
    }

    private List<Path> publicFiles(Path root) {
        List<Path> files = new ArrayList<>();
        for (String path : lists.publicPaths()) {
            Path entry = root.resolve(path);
            if (path.endsWith("/")) {
                files.addAll(filesUnder(root, entry));
            } else if (Files.isRegularFile(entry)) {
                files.add(entry);
            }
        }
        return files;
    }

    private List<Finding> findingsInFile(String relative, Path file, Set<String> namesChecked) {
        List<Finding> findings = new ArrayList<>(nameFindings(relative, namesChecked));
        Optional<List<String>> lines = textLines(file).map(PlainNamesCheck::withoutIntegrityHashes);
        if (lines.isEmpty()) {
            return findings;
        }
        String name = file.getFileName().toString();
        if (name.endsWith(".java")) {
            findings.addAll(javaFindings(relative, JavaText.of(lines.get())));
        } else if (name.endsWith(".md")) {
            findings.addAll(markdownFindings(relative, MarkdownText.of(lines.get())));
        } else if (name.endsWith(".yml") || name.endsWith(".yaml")) {
            findings.addAll(proseFindings(relative, lines.get(), FindingKind.PROSE_SHORT_FORM));
        } else {
            findings.addAll(otherTextFindings(relative, lines.get()));
        }
        findings.addAll(textFormFindings(relative, lines.get()));
        findings.addAll(oldTerms.inFile(relative, lines.get()));
        return findings;
    }

    private List<Finding> nameFindings(String relative, Set<String> namesChecked) {
        List<Finding> findings = new ArrayList<>();
        String[] segments = relative.split("/");
        StringBuilder path = new StringBuilder();
        for (String segment : segments) {
            path.append(path.isEmpty() ? "" : "/").append(segment);
            if (!namesChecked.add(path.toString())) {
                continue;
            }
            findings.addAll(oldTerms.inName(path.toString(), segment));
            Matcher token = TOKEN.matcher(segment);
            while (token.find()) {
                for (String word : words(token.group())) {
                    oldNameForm(word).ifPresent(form -> findings.add(
                            new Finding(path.toString(), 0, FindingKind.FILE_NAME, word, form.writeInstead())));
                }
            }
        }
        return findings;
    }

    private List<Finding> javaFindings(String relative, JavaText java) {
        List<Finding> findings = new ArrayList<>();
        for (int index = 0; index < java.code().size(); index++) {
            Matcher name = JAVA_NAME.matcher(java.code().get(index));
            while (name.find()) {
                FindingKind kind = CONSTANT.matcher(name.group()).matches()
                        ? FindingKind.CONSTANT : FindingKind.IDENTIFIER;
                for (String word : words(name.group())) {
                    int line = index + 1;
                    oldNameForm(word).ifPresent(form ->
                            findings.add(new Finding(relative, line, kind, word, form.writeInstead())));
                }
            }
        }
        findings.addAll(proseFindings(relative, java.comments(), FindingKind.PROSE_SHORT_FORM));
        findings.addAll(otherTextFindings(relative, java.literals()));
        return findings;
    }

    private List<Finding> markdownFindings(String relative, MarkdownText markdown) {
        List<Finding> findings = new ArrayList<>();
        findings.addAll(proseFindings(relative, markdown.prose(), FindingKind.PROSE_SHORT_FORM));
        findings.addAll(proseFindings(relative, markdown.codeSpans(), FindingKind.CODE_SPAN));
        findings.addAll(otherTextFindings(relative, markdown.fenced()));
        return findings;
    }

    private List<Finding> proseFindings(String relative, List<String> lines, FindingKind wordKind) {
        List<Finding> findings = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            Matcher token = TOKEN.matcher(LINK_TARGET.matcher(lines.get(index)).replaceAll(" "));
            while (token.find()) {
                // A constant's words are never read as acronyms, only checked against the old forms.
                boolean constant = PROSE_CONSTANT.matcher(token.group()).matches();
                for (String word : words(token.group())) {
                    int line = index + 1;
                    Optional<Finding> finding = constant
                            ? oldFormFinding(relative, line, word, wordKind)
                            : acronymOrOldFormFinding(relative, line, word, wordKind);
                    finding.ifPresent(findings::add);
                }
            }
        }
        return findings;
    }

    private Optional<Finding> acronymOrOldFormFinding(String relative, int line, String word, FindingKind wordKind) {
        String singular = singular(word);
        if (PlainNamesLists.isCapitalRun(singular) && !lists.allows(singular)) {
            // In a code span both an acronym and a lowercase short form are reported as the code span they sit in.
            FindingKind kind = wordKind == FindingKind.CODE_SPAN ? wordKind : FindingKind.PROSE_ACRONYM;
            return Optional.of(new Finding(relative, line, kind, word,
                    "write the whole words; a short form a tester meets at work goes on the keep list"));
        }
        return oldFormFinding(relative, line, word, wordKind);
    }

    private Optional<Finding> oldFormFinding(String relative, int line, String word, FindingKind wordKind) {
        return oldWordForm(singular(word))
                .map(form -> new Finding(relative, line, wordKind, word, form.writeInstead()));
    }

    private static String singular(String word) {
        return PLURAL_ACRONYM.matcher(word).matches() ? word.substring(0, word.length() - 1) : word;
    }

    private List<Finding> otherTextFindings(String relative, List<String> lines) {
        List<Finding> findings = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            Matcher token = TOKEN.matcher(lines.get(index));
            while (token.find()) {
                for (String word : words(token.group())) {
                    int line = index + 1;
                    oldWordForm(word).ifPresent(form -> findings.add(
                            new Finding(relative, line, FindingKind.OTHER_TEXT, word, form.writeInstead())));
                }
            }
        }
        return findings;
    }

    private List<Finding> textFormFindings(String relative, List<String> lines) {
        List<Finding> findings = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            for (OldForm form : lists.oldForms()) {
                int line = index + 1;
                form.foundIn(lines.get(index)).ifPresent(text -> findings.add(
                        new Finding(relative, line, FindingKind.OTHER_TEXT, text, form.writeInstead())));
            }
        }
        return findings;
    }

    private Optional<OldForm> oldWordForm(String word) {
        String lowercase = word.toLowerCase(Locale.ROOT);
        return lists.oldForms().stream().filter(form -> form.isWord(lowercase)).findFirst();
    }

    private Optional<OldForm> oldNameForm(String word) {
        String lowercase = word.toLowerCase(Locale.ROOT);
        return lists.oldForms().stream().filter(form -> form.isNameWord(lowercase)).findFirst();
    }

    private static Optional<List<String>> textLines(Path file) {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot read " + file, failure);
        }
        for (byte value : bytes) {
            // A zero byte marks a binary file, which has no text to check.
            if (value == 0) {
                return Optional.empty();
            }
        }
        return Optional.of(new String(bytes, StandardCharsets.UTF_8).lines().toList());
    }

    private static List<String> withoutIntegrityHashes(List<String> lines) {
        return lines.stream().map(line -> INTEGRITY_HASH.matcher(line).replaceAll("$1")).toList();
    }

    private static String relative(Path root, Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }

    private static List<Path> filesUnder(Path root, Path folder) {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        FileWalk walk = new FileWalk(root);
        try {
            Files.walkFileTree(folder, walk);
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot walk " + folder, failure);
        }
        return walk.files.stream().sorted().toList();
    }

    private static final class FileWalk extends SimpleFileVisitor<Path> {

        private final Path root;
        private final List<Path> files = new ArrayList<>();

        FileWalk(Path root) {
            this.root = root;
        }

        @Override
        public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
            boolean skipped = SKIPPED_FOLDERS.contains(directory.getFileName().toString())
                    || (!directory.equals(root) && Files.exists(directory.resolve(".git")));
            return skipped ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
            if (attributes.isRegularFile()) {
                files.add(file);
            }
            return FileVisitResult.CONTINUE;
        }
    }
}

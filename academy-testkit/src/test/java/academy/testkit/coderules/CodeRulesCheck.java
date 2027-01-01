package academy.testkit.coderules;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/**
 * Checks Java files against the rule groups their row of the path table turns on. It parses with the system
 * compiler and compiles nothing, so a file is read exactly as written.
 */
final class CodeRulesCheck {

    /** The breaking fixtures, one folder per kind of finding. */
    static final String FIXTURES = "academy-testkit/src/test/resources/code-rules/fixtures/";

    // Never entered at any depth, whatever the ignore files say: git's own folder and build output.
    private static final Set<String> SKIPPED_FOLDERS = Set.of(".git", "target", "node_modules");

    private final PathTable table = PathTable.ofThisRepository();

    /** Every finding in the Java files of the repository, each file read by the rules of its row. */
    List<Finding> findingsIn(Path root) {
        List<Finding> findings = new ArrayList<>();
        List<Path> placed = new ArrayList<>();
        for (Path file : javaFilesUnder(root, root, IgnoredFolders.under(root))) {
            String relative = relative(root, file);
            if (table.groupsFor(relative).isPresent()) {
                placed.add(file);
            } else {
                findings.add(new Finding(relative, 0, FindingKind.NO_ROW, "no row of the path table names this file"));
            }
        }
        findings.addAll(findingsInFiles(root, placed, relative -> table.groupsFor(relative).orElseThrow(),
                ConsoleWriters.read(root)));
        return findings;
    }

    /** Every finding in the Java files of one folder with every rule group on, as a breaking fixture is read. */
    List<Finding> findingsInFolder(Path root, String folder) {
        return findingsInFolder(root, folder, ConsoleWriters.read(root));
    }

    /** As {@link #findingsInFolder(Path, String)}, with this list of console writers in place of the repository's. */
    List<Finding> findingsInFolder(Path root, String folder, ConsoleWriters writers) {
        Set<RuleGroup> everyGroup = EnumSet.allOf(RuleGroup.class);
        List<Path> files = javaFilesUnder(root, root.resolve(folder), new IgnoredFolders(Set.of(), Set.of()));
        return findingsInFiles(root, files, relative -> everyGroup, writers);
    }

    private static List<Finding> findingsInFiles(Path root, List<Path> files,
            Function<String, Set<RuleGroup>> groupsOfFile, ConsoleWriters writers) {
        if (files.isEmpty()) {
            return List.of();
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager fileManager =
                     compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            JavacTask task = (JavacTask) compiler.getTask(null, fileManager, diagnostics, List.of("-proc:none"), null,
                    fileManager.getJavaFileObjectsFromPaths(files));
            DocTrees trees = DocTrees.instance(task);
            List<Finding> findings = new ArrayList<>();
            for (CompilationUnitTree unit : task.parse()) {
                String relative = relative(root, Path.of(unit.getSourceFile().toUri()));
                JavaSource source = new JavaSource(relative, unit, trees);
                for (RuleGroup group : groupsOfFile.apply(relative)) {
                    scanners(group, source, writers).forEach(scanner -> findings.addAll(scanner.findings()));
                }
            }
            failOnParseErrors(diagnostics);
            return findings;
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot read the Java files under " + root, failure);
        }
    }

    private static List<RuleScanner> scanners(RuleGroup group, JavaSource source, ConsoleWriters writers) {
        return switch (group) {
            case ASSERTJ_ONLY -> List.of(new AssertionScanner(source));
            case READABLE_JAVA -> List.of(new NameScanner(source), new ShapeScanner(source));
            case PRIVATE_NESTED_CLASSES -> List.of(new NestedClassScanner(source));
            case JAVADOC -> List.of(new JavadocScanner(source));
            case NO_CONSOLE_PRINT -> List.of(new ConsolePrintScanner(source, writers));
        };
    }

    // A file that does not parse would pass every rule unread, so it fails the check instead.
    private static void failOnParseErrors(DiagnosticCollector<JavaFileObject> diagnostics) {
        List<String> errors = diagnostics.getDiagnostics().stream()
                .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                .map(diagnostic -> diagnostic.getSource().getName() + ":" + diagnostic.getLineNumber() + ": "
                        + diagnostic.getMessage(Locale.ROOT))
                .toList();
        if (!errors.isEmpty()) {
            throw new IllegalStateException("Java files that do not parse, so no rule could read them:\n"
                    + String.join("\n", errors));
        }
    }

    private static String relative(Path root, Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }

    private static List<Path> javaFilesUnder(Path root, Path folder, IgnoredFolders ignored) {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        JavaFileWalk walk = new JavaFileWalk(root, folder, ignored);
        try {
            Files.walkFileTree(folder, walk);
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot walk " + folder, failure);
        }
        return walk.files.stream().sorted().toList();
    }

    private static final class JavaFileWalk extends SimpleFileVisitor<Path> {

        private final Path root;
        private final Path start;
        private final IgnoredFolders ignored;
        private final List<Path> files = new ArrayList<>();

        JavaFileWalk(Path root, Path start, IgnoredFolders ignored) {
            this.root = root;
            this.start = start;
            this.ignored = ignored;
        }

        @Override
        public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
            if (directory.equals(start)) {
                return FileVisitResult.CONTINUE;
            }
            String name = directory.getFileName().toString();
            // A folder with its own .git is another clone or a worktree, not this repository.
            boolean skipped = SKIPPED_FOLDERS.contains(name) || ignored.contains(name, relative(root, directory))
                    || Files.exists(directory.resolve(".git"));
            return skipped ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
            if (attributes.isRegularFile() && file.getFileName().toString().endsWith(".java")) {
                files.add(file);
            }
            return FileVisitResult.CONTINUE;
        }
    }
}

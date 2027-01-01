package academy.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The test methods of the Java files in one folder, read as text: each method's annotations and
 * the numbered lines of its body. Lessons ship code that a learner completes, so the linter reads
 * source, never compiled classes.
 */
final class TestSource {

    record Line(int number, String text) {

        String comment() {
            return text.strip();
        }
    }

    record Method(Path file, String name, int line, String annotations, List<Line> body) {

        Optional<String> lesson() {
            return first(LESSON, annotations);
        }

        boolean badExample() {
            return BAD_EXAMPLE.matcher(annotations).find();
        }

        /** The {@code of} value of {@code @GradedAgainstBugs}, when it has one. */
        Optional<String> gradedOf() {
            return first(GRADED_OF, annotations);
        }

        /** Every {@code // TODO} line with the {@code //} lines that continue it. */
        List<Line> todoLines() {
            List<Line> todo = new ArrayList<>();
            boolean inTodo = false;
            for (Line line : body) {
                boolean todoStart = line.comment().startsWith("// TODO");
                inTodo = todoStart || inTodo && line.comment().startsWith("//");
                if (inTodo) {
                    todo.add(line);
                }
            }
            return List.copyOf(todo);
        }
    }

    private static final Pattern LESSON = Pattern.compile("@Lesson\\(\\s*\"([^\"]*)\"\\s*\\)");
    private static final Pattern BAD_EXAMPLE = Pattern.compile("@BadExample\\b");
    private static final Pattern GRADED_OF =
            Pattern.compile("@GradedAgainstBugs\\(\\s*of\\s*=\\s*\"([^\"]*)\"\\s*\\)");
    private static final Pattern DECLARATION = Pattern.compile("^\\s+(?:[\\w<>\\[\\],?]+\\s+)*void\\s+(\\w+)\\s*\\(");

    private TestSource() {
    }

    /** The test methods of every Java file directly in the folder; none when the folder does not exist. */
    static List<Method> methods(Path folder) {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> file.getFileName().toString().endsWith(".java")).sorted()
                    .flatMap(file -> methodsOf(file).stream()).toList();
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot list " + folder, unreadable);
        }
    }

    /** Annotated {@code void} methods declared directly in the file's top-level class. */
    static List<Method> methodsOf(Path file) {
        List<String> texts = DocsChecker.lines(file);
        List<Method> methods = new ArrayList<>();
        StringBuilder annotations = new StringBuilder();
        int depth = 0;
        for (int index = 0; index < texts.size(); index++) {
            String text = texts.get(index);
            String stripped = text.strip();
            Matcher declaration = DECLARATION.matcher(text);
            if (depth != 1) {
                depth += braces(text);
            } else if (stripped.startsWith("@") || openParens(annotations) > 0) {
                // An annotation's own braces, as in @CsvSource({...}), balance inside it.
                annotations.append(text).append('\n');
            } else if (declaration.find() && !annotations.isEmpty()) {
                int open = openingBrace(texts, index);
                int close = closingBrace(texts, open);
                methods.add(new Method(file, declaration.group(1), index + 1, annotations.toString(),
                        lines(texts, open + 1, close)));
                annotations.setLength(0);
                index = close;
            } else if (!stripped.isEmpty() && !isComment(stripped)) {
                annotations.setLength(0);
                depth += braces(text);
            }
        }
        return List.copyOf(methods);
    }

    private static Optional<String> first(Pattern pattern, String text) {
        Matcher match = pattern.matcher(text);
        return match.find() ? Optional.of(match.group(1)) : Optional.empty();
    }

    private static boolean isComment(String stripped) {
        return stripped.startsWith("//") || stripped.startsWith("/*") || stripped.startsWith("*");
    }

    private static int openParens(CharSequence text) {
        int open = 0;
        for (char character : code(text.toString()).toCharArray()) {
            open += character == '(' ? 1 : character == ')' ? -1 : 0;
        }
        return open;
    }

    private static int braces(String text) {
        int depth = 0;
        for (char character : code(text).toCharArray()) {
            depth += character == '{' ? 1 : character == '}' ? -1 : 0;
        }
        return depth;
    }

    private static int openingBrace(List<String> texts, int from) {
        for (int index = from; index < texts.size(); index++) {
            if (code(texts.get(index)).contains("{")) {
                return index;
            }
        }
        throw new IllegalStateException("A method declared on line " + (from + 1) + " has no body.");
    }

    private static int closingBrace(List<String> texts, int open) {
        int depth = 0;
        for (int index = open; index < texts.size(); index++) {
            depth += braces(texts.get(index));
            if (depth == 0) {
                return index;
            }
        }
        throw new IllegalStateException("A method body that opens on line " + (open + 1) + " never closes.");
    }

    private static List<Line> lines(List<String> texts, int from, int to) {
        List<Line> lines = new ArrayList<>();
        for (int index = from; index < to; index++) {
            lines.add(new Line(index + 1, texts.get(index)));
        }
        return List.copyOf(lines);
    }

    private static String code(String text) {
        // Braces and parentheses inside literals and line comments must not count.
        String noLiterals = text.replaceAll("\"(?:\\\\.|[^\"\\\\])*\"", "\"\"")
                .replaceAll("'(?:\\\\.|[^'\\\\])'", "''");
        int comment = noLiterals.indexOf("//");
        return comment >= 0 ? noLiterals.substring(0, comment) : noLiterals;
    }
}

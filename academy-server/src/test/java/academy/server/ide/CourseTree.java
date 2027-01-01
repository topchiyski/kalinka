package academy.server.ide;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * A small computer for the IDE tests, in a temporary folder: a clone with one course, "demo", in
 * courses/demo-course, its files of every kind a request may name, and two installed IDE programs that are not real
 * programs. Building it again over the same folder changes nothing.
 */
final class CourseTree {

    static final String COURSE = "demo";
    /** The test file every opening case opens; it has {@link #TEST_LINES} lines. */
    static final String TEST_FILE = "src/test/java/demo/FirstTest.java";
    static final int TEST_LINES = 20;
    /** A course file in a folder whose name holds a space and Cyrillic letters; it has 5 lines. */
    static final String CYRILLIC_FILE = "Мои тесты/ПервыйТест.java";
    static final String INTELLIJ_PROGRAM = "programs/JetBrains/IntelliJ IDEA 2026.3.1/bin/idea64.exe";
    static final String VISUAL_STUDIO_CODE_PROGRAM = "local/Programs/Microsoft VS Code/Code.exe";

    private static final String LESSON = """
            ---
            id: demo/01-demo
            course: demo
            order: 1
            title: A demo lesson
            claim: I can open a file in my IDE.
            items: []
            ---
            The lesson text.
            """;

    private CourseTree() {
    }

    /** Builds the computer in {@code computer} and answers the clone's folder. */
    static Path in(Path computer) {
        try {
            return build(computer);
        } catch (IOException failure) {
            throw new UncheckedIOException("cannot build the test computer in " + computer, failure);
        }
    }

    /** The course folder of the clone {@link #in} answered. */
    static Path courseFolder(Path clone) {
        return clone.resolve("courses/demo-course");
    }

    private static Path build(Path computer) throws IOException {
        Path clone = computer.resolve("clone");
        Files.createDirectories(clone.resolve(".mvn"));
        Path course = courseFolder(clone);
        write(course.resolve("lessons/01-demo.md"), LESSON);
        write(course.resolve(TEST_FILE), lines(TEST_LINES));
        write(course.resolve("notes.md"), lines(3));
        write(course.resolve("-dash.java"), lines(5));
        write(course.resolve(CYRILLIC_FILE), lines(5));
        write(course.resolve("target/Built.java"), lines(3));
        write(course.resolve(".git/notes.md"), lines(3));
        for (String other : new String[] {"Program.class", "tool.exe", "run.bat", "README"}) {
            write(course.resolve(other), lines(3));
        }
        write(clone.resolve("secret.java"), lines(3));
        write(computer.resolve(INTELLIJ_PROGRAM), "not a real program");
        write(computer.resolve(VISUAL_STUDIO_CODE_PROGRAM), "not a real program");
        return clone;
    }

    private static String lines(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(line -> "// line " + line + "\n").collect(Collectors.joining());
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }
}

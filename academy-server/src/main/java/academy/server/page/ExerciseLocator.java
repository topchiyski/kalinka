package academy.server.page;

import academy.server.catalog.Lesson;
import academy.server.ide.CourseFolder;
import academy.server.page.LessonsModel.ExerciseEntry;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Finds where the learner writes each exercise's test, by reading the course's own test files. It reads only inside
 * the course folder, never a build folder or a folder whose name starts with a dot, and its answer holds no absolute
 * path. When it cannot prove a single place, it gives none rather than a guess.
 */
@Component
class ExerciseLocator {

    private static final String TEST_SOURCES = "src/test/java";
    private static final String JAVA = ".java";
    // The same folders the Open in IDE checks refuse, so every place found is one a later open request accepts.
    private static final String BUILD_FOLDER = "target";
    private static final String HIDDEN = ".";
    private static final String TODO = "// TODO";
    private static final String PREDICTION = "// Prediction";
    private static final String CLOSING_BRACE = "}";

    private final CourseFolder courseFolder;

    ExerciseLocator(CourseFolder courseFolder) {
        this.courseFolder = courseFolder;
    }

    /** The place of each exercise of {@code lesson} that exactly one test file names, by exercise ID. */
    Map<String, ExercisePlace> places(Lesson lesson) {
        List<String> exercises = LessonsModelBuilder.exercises(lesson, Map.of()).stream()
                .map(ExerciseEntry::item).toList();
        return courseFolder.folderOf(lesson.course()).map(folder -> find(folder, exercises)).orElse(Map.of());
    }

    /** The place of each of {@code exerciseIds} that exactly one test file under {@code courseFolder} names. */
    static Map<String, ExercisePlace> find(Path courseFolder, List<String> exerciseIds) {
        Optional<List<TestFile>> files = testFiles(courseFolder);
        if (files.isEmpty()) {
            return Map.of();
        }
        Map<String, ExercisePlace> places = new LinkedHashMap<>();
        for (String exerciseId : exerciseIds) {
            List<Mark> marks = marks(files.get(), exerciseId);
            if (marks.size() == 1) {
                places.put(exerciseId, place(exerciseId, marks.getFirst()));
            }
        }
        return Map.copyOf(places);
    }

    private static Optional<List<TestFile>> testFiles(Path courseFolder) {
        try (Stream<Path> walk = Files.walk(courseFolder.resolve(TEST_SOURCES))) {
            Path realCourse = courseFolder.toRealPath();
            List<TestFile> files = new ArrayList<>();
            for (Path file : walk.filter(path -> isTestFile(courseFolder, path)).toList()) {
                if (file.toRealPath().startsWith(realCourse)) {
                    files.add(read(courseFolder, file));
                }
            }
            return Optional.of(files);
        } catch (IOException | UncheckedIOException unreadable) {
            // No test sources gives no place; a file the locator cannot read might name an exercise too, so no
            // exercise gets a place it cannot prove.
            return Optional.empty();
        }
    }

    private static boolean isTestFile(Path courseFolder, Path path) {
        boolean skipped = StreamSupport.stream(courseFolder.relativize(path).spliterator(), false)
                .map(Path::toString)
                .anyMatch(segment -> segment.equals(BUILD_FOLDER) || segment.startsWith(HIDDEN));
        return !skipped && path.getFileName().toString().endsWith(JAVA) && Files.isRegularFile(path);
    }

    private static TestFile read(Path courseFolder, Path file) throws IOException {
        String path = StreamSupport.stream(courseFolder.relativize(file).spliterator(), false)
                .map(Path::toString).collect(Collectors.joining("/"));
        return new TestFile(path, file.getFileName().toString(), Files.readAllLines(file, StandardCharsets.UTF_8));
    }

    private static List<Mark> marks(List<TestFile> files, String exerciseId) {
        String lessonLine = "@Lesson(\"" + exerciseId + "\")";
        return files.stream()
                .flatMap(file -> IntStream.range(0, file.lines().size())
                        .filter(index -> file.lines().get(index).strip().equals(lessonLine))
                        .mapToObj(index -> new Mark(file, index)))
                .toList();
    }

    private static ExercisePlace place(String exerciseId, Mark mark) {
        List<String> lines = mark.file().lines();
        int body = mark.index() + 1;
        int end = methodEnd(lines, body, indentation(lines.get(mark.index())));
        OptionalInt todo = firstLineStarting(lines, body, end, TODO);
        OptionalInt prediction = firstLineStarting(lines, body, todo.orElse(end), PREDICTION);
        int line = todo.orElse(mark.index()) + 1;
        OptionalInt predictionLine = prediction.isPresent() ? OptionalInt.of(prediction.getAsInt() + 1)
                : OptionalInt.empty();
        return new ExercisePlace(exerciseId, mark.file().path(), mark.file().fileName(), line, predictionLine);
    }

    private static int methodEnd(List<String> lines, int from, int indentation) {
        return IntStream.range(from, lines.size())
                .filter(index -> lines.get(index).strip().equals(CLOSING_BRACE)
                        && indentation(lines.get(index)) == indentation)
                .findFirst().orElse(lines.size());
    }

    private static OptionalInt firstLineStarting(List<String> lines, int from, int to, String prefix) {
        return IntStream.range(from, to).filter(index -> lines.get(index).strip().startsWith(prefix)).findFirst();
    }

    private static int indentation(String line) {
        return line.length() - line.stripLeading().length();
    }

    // The path is the one inside the course folder, its parts joined by "/", so no absolute path leaves the locator.
    private record TestFile(String path, String fileName, List<String> lines) {
    }

    // The index counts the file's lines from 0; the place counts them from 1, as an editor does.
    private record Mark(TestFile file, int index) {
    }
}

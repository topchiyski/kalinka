package academy.server.catalog;

import academy.core.home.AcademyHomeResolver;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The lessons of every course in the clone, read once from the front-matter of {@code courses/<course>/lessons/*.md}.
 * It only reads: a missing repository root or a broken lesson file gives one warning, and the server still starts.
 */
public final class LessonCatalog {

    private static final YAMLMapper YAML = new YAMLMapper();
    private static final String FENCE = "---";

    private final List<Lesson> lessons;
    private final Map<String, String> currentIds = new HashMap<>();

    private LessonCatalog(List<Lesson> lessons) {
        this.lessons = List.copyOf(lessons);
        for (Lesson lesson : lessons) {
            for (CatalogItem item : lesson.items()) {
                item.aliases().forEach(alias -> currentIds.putIfAbsent(alias, item.id()));
            }
        }
    }

    /** Reads the lessons under the nearest folder with a {@code .mvn} folder, from {@code start} up. */
    public static LessonCatalog read(Path start, Consumer<String> warnings) {
        Path from = start.toAbsolutePath().normalize();
        Optional<Path> repository = AcademyHomeResolver.findRepoRoot(from);
        if (repository.isEmpty()) {
            warnings.accept("Kalinka: no repository root (a folder with .mvn) at or above " + from
                    + ", so no lesson is listed. Start Kalinka from its clone.");
            return new LessonCatalog(List.of());
        }
        List<Lesson> lessons = new ArrayList<>();
        for (Path file : lessonFiles(repository.get(), warnings)) {
            readLesson(file, warnings).ifPresent(lessons::add);
        }
        lessons.sort(Comparator.comparing(Lesson::course).thenComparingInt(Lesson::order));
        return new LessonCatalog(lessons);
    }

    /** Every lesson that was read, by course and then by order. */
    public List<Lesson> lessons() {
        return lessons;
    }

    /** The item's ID today: the item that lists {@code itemId} under {@code aliases}, or {@code itemId} itself. */
    public String currentId(String itemId) {
        return currentIds.getOrDefault(itemId, itemId);
    }

    private static List<Path> lessonFiles(Path repository, Consumer<String> warnings) {
        Path courses = repository.resolve("courses");
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> courseFolders = Files.newDirectoryStream(courses, Files::isDirectory)) {
            for (Path course : courseFolders) {
                files.addAll(markdownFiles(course.resolve("lessons")));
            }
        } catch (IOException failure) {
            warnings.accept("Kalinka: cannot list the lessons under " + courses + " (" + failure
                    + "), so no lesson is listed.");
            return List.of();
        }
        files.sort(Comparator.naturalOrder());
        return files;
    }

    private static List<Path> markdownFiles(Path lessonsFolder) throws IOException {
        if (!Files.isDirectory(lessonsFolder)) {
            return List.of();
        }
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> markdown = Files.newDirectoryStream(lessonsFolder, "*.md")) {
            markdown.forEach(files::add);
        }
        return files;
    }

    private static Optional<Lesson> readLesson(Path file, Consumer<String> warnings) {
        try {
            return Optional.of(lesson(frontMatter(Files.readAllLines(file, StandardCharsets.UTF_8))));
        } catch (IOException | JacksonException | IllegalArgumentException unreadable) {
            warnings.accept("Kalinka: skipped the lesson file " + file + ": " + unreadable.getMessage()
                    + ". The other lessons are still read.");
            return Optional.empty();
        }
    }

    private static JsonNode frontMatter(List<String> lines) {
        if (lines.isEmpty() || !lines.getFirst().strip().equals(FENCE)) {
            throw new IllegalArgumentException("line 1 is not " + FENCE + ", so the file has no front-matter");
        }
        for (int closing = 1; closing < lines.size(); closing++) {
            if (lines.get(closing).strip().equals(FENCE)) {
                return YAML.readTree(String.join("\n", lines.subList(1, closing)));
            }
        }
        throw new IllegalArgumentException("the front-matter has no closing " + FENCE + " line");
    }

    private static Lesson lesson(JsonNode values) {
        if (values == null || !values.isObject()) {
            throw new IllegalArgumentException("the front-matter is not a map of keys such as id and items");
        }
        JsonNode order = values.path("order");
        if (!order.isIntegralNumber()) {
            throw new IllegalArgumentException("the front-matter has no whole-number order");
        }
        List<CatalogItem> items = new ArrayList<>();
        for (JsonNode item : values.path("items")) {
            items.add(item(item));
        }
        return new Lesson(text(values, "id"), text(values, "course"), order.intValue(), text(values, "title"),
                text(values, "claim"), items);
    }

    private static CatalogItem item(JsonNode values) {
        List<String> aliases = new ArrayList<>();
        for (JsonNode alias : values.path("aliases")) {
            if (alias.isString()) {
                aliases.add(alias.stringValue());
            }
        }
        JsonNode finalProject = values.path("finalProject");
        return new CatalogItem(text(values, "id"), text(values, "type"), aliases, count(values.path("visibleBugs")),
                count(values.path("hiddenBugs")), finalProject.isBoolean() && finalProject.booleanValue());
    }

    private static String text(JsonNode values, String key) {
        JsonNode value = values.path(key);
        if (!value.isString() || value.stringValue().isBlank()) {
            throw new IllegalArgumentException("the front-matter has no " + key + " text");
        }
        return value.stringValue();
    }

    private static int count(JsonNode value) {
        // A missing count is 0, as the course's catalog check reads it (TEST-CONDITION-CONTENT-13).
        return value.isIntegralNumber() ? value.intValue() : 0;
    }
}

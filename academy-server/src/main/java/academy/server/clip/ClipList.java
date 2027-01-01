package academy.server.clip;

import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.catalog.LessonCatalog;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * The clips of every course, read once from {@code lessons/clips/clips.yaml} in the course's folder. A course with no
 * list has no clip. An entry that breaks a rule is left out with one warning, and the others are still read, so a
 * mistake in the list never stops the server and never puts a broken clip on a page.
 */
public final class ClipList {

    static final Path FOLDER = Path.of("lessons", "clips");
    static final String FILE = "clips.yaml";
    /** The largest video file a list may name: 50 MB. */
    static final long MOST_BYTES = 50_000_000;
    static final int MOST_CLIPS_IN_A_LESSON = 3;

    private static final YAMLMapper YAML = new YAMLMapper();
    // Never the exercise or the prediction: a clip there would give the answer away.
    private static final Set<String> STEPS = Set.of("real-incident", "theory", "example");
    // The item becomes a file name and an address, so it holds nothing that means something in either.
    private static final Pattern ITEM = Pattern.compile("[a-z0-9-]+(?:/[a-z0-9-]+){2}");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    // A tag of its own kind, so a clip never comes from a release of Kalinka itself.
    private static final Pattern RELEASE = Pattern.compile("clips-[0-9a-z-]{1,40}");

    private final List<Clip> clips;

    private ClipList(List<Clip> clips) {
        this.clips = List.copyOf(clips);
    }

    /** Reads the list of every course of {@code catalog} that {@code courseFolder} finds a folder for. */
    static ClipList read(LessonCatalog catalog, Function<String, Optional<Path>> courseFolder,
                         Consumer<String> warnings) {
        List<Clip> clips = new ArrayList<>();
        for (String course : catalog.lessons().stream().map(Lesson::course).distinct().toList()) {
            courseFolder.apply(course).map(folder -> folder.resolve(FOLDER))
                    .filter(folder -> Files.isRegularFile(folder.resolve(FILE)))
                    .ifPresent(folder -> clips.addAll(course(folder, course, catalog, warnings)));
        }
        return new ClipList(clips);
    }

    /** Every clip that was read, each lesson's own in the order of the lesson's steps. */
    public List<Clip> clips() {
        return clips;
    }

    /** The clips of {@code lesson}, in the order of its steps. */
    public List<Clip> of(Lesson lesson) {
        return lesson.items().stream()
                .flatMap(item -> clips.stream().filter(clip -> clip.item().equals(item.id())))
                .toList();
    }

    private static List<Clip> course(Path folder, String course, LessonCatalog catalog, Consumer<String> warnings) {
        Path file = folder.resolve(FILE);
        List<Clip> clips = new ArrayList<>();
        for (JsonNode entry : entries(file, warnings)) {
            try {
                clips.add(clip(entry, folder, lessonItems(course, catalog), clips));
            } catch (IOException | IllegalArgumentException broken) {
                warnings.accept("Kalinka: skipped a clip of " + file + ": " + broken.getMessage()
                        + ". The other clips are still read.");
            }
        }
        return clips;
    }

    private static List<JsonNode> entries(Path file, Consumer<String> warnings) {
        try {
            JsonNode clips = YAML.readTree(Files.readString(file, StandardCharsets.UTF_8)).path("clips");
            if (clips.isArray()) {
                List<JsonNode> entries = new ArrayList<>();
                clips.forEach(entries::add);
                return entries;
            }
            warnings.accept("Kalinka: " + file + " holds no list named clips, so its course has no clip.");
        } catch (IOException | JacksonException unreadable) {
            warnings.accept("Kalinka: cannot read " + file + " (" + unreadable.getMessage()
                    + "), so its course has no clip.");
        }
        return List.of();
    }

    private static List<CatalogItem> lessonItems(String course, LessonCatalog catalog) {
        return catalog.lessons().stream().filter(lesson -> lesson.course().equals(course))
                .flatMap(lesson -> lesson.items().stream()).toList();
    }

    private static Clip clip(JsonNode entry, Path folder, List<CatalogItem> items, List<Clip> before)
            throws IOException {
        String item = text(entry, "item", ITEM);
        String step = items.stream().filter(candidate -> candidate.id().equals(item)).map(CatalogItem::type)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("no lesson has the item " + item));
        if (!STEPS.contains(step)) {
            throw new IllegalArgumentException(item + " is of type " + step + ", and a clip shows only "
                    + "a real incident, the theory or an example");
        }
        if (before.stream().anyMatch(clip -> clip.item().equals(item))) {
            throw new IllegalArgumentException(item + " has a clip already");
        }
        String lesson = item.substring(0, item.lastIndexOf('/') + 1);
        if (before.stream().filter(clip -> clip.item().startsWith(lesson)).count() == MOST_CLIPS_IN_A_LESSON) {
            throw new IllegalArgumentException("the lesson of " + item + " has " + MOST_CLIPS_IN_A_LESSON
                    + " clips already");
        }
        int version = (int) number(entry, "version", Integer.MAX_VALUE);
        return new Clip(item, step, version, (int) number(entry, "seconds", Integer.MAX_VALUE),
                number(entry, "bytes", MOST_BYTES), text(entry, "sha256", SHA256),
                text(entry, "release", RELEASE),
                Captions.read(Files.readString(folder.resolve(Clip.name(item, version) + Clip.CAPTIONS),
                        StandardCharsets.UTF_8)));
    }

    private static String text(JsonNode entry, String key, Pattern shape) {
        JsonNode value = entry.path(key);
        if (!value.isString() || !shape.matcher(value.stringValue()).matches()) {
            throw new IllegalArgumentException("its " + key + " is not a text of the shape " + shape);
        }
        return value.stringValue();
    }

    private static long number(JsonNode entry, String key, long most) {
        JsonNode value = entry.path(key);
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() < 1
                || value.longValue() > most) {
            throw new IllegalArgumentException("its " + key + " is not a whole number from 1 to " + most);
        }
        return value.longValue();
    }
}

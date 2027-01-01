package academy.testkit;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The YAML front-matter of a lesson: the lines between the first line {@code ---} and the next
 * {@code ---}. The values stay a tree, so a lint rule can report a value of the wrong kind
 * instead of the reader failing on it. Public for the course's content checks, which read the
 * bug counts of each item.
 */
public record FrontMatter(Path file, List<String> lines, JsonNode values) {

    /** One entry of {@code items}, with all its keys. */
    public record Item(String id, String type, JsonNode values) {

        public boolean finalProject() {
            JsonNode finalProject = values.path("finalProject");
            return finalProject.isBoolean() && finalProject.booleanValue();
        }

        Optional<String> of() {
            return scalar(values.path("of"));
        }

        List<String> aliases() {
            List<String> aliases = new ArrayList<>();
            for (JsonNode alias : values.path("aliases")) {
                scalar(alias).ifPresent(aliases::add);
            }
            return List.copyOf(aliases);
        }
    }

    private static final YAMLMapper YAML = new YAMLMapper();
    private static final String FENCE = "---";

    /** Reads the front-matter of a lesson file; a missing or broken one fails with the file and the line. */
    public static FrontMatter read(Path lesson) {
        List<String> fileLines = DocsChecker.lines(lesson);
        int closing = closingFence(lesson, fileLines);
        List<String> frontMatter = List.copyOf(fileLines.subList(0, closing + 1));
        return new FrontMatter(lesson, frontMatter, parse(lesson, frontMatter.subList(1, closing)));
    }

    /** The 1-based line of the closing {@code ---}. */
    int lastLine() {
        return lines.size();
    }

    Optional<String> text(String key) {
        return scalar(values.path(key));
    }

    OptionalInt number(String key) {
        JsonNode value = values.path(key);
        return value.isIntegralNumber() ? OptionalInt.of(value.intValue()) : OptionalInt.empty();
    }

    JsonNode node(String key) {
        return values.path(key);
    }

    public List<Item> items() {
        List<Item> items = new ArrayList<>();
        for (JsonNode item : values.path("items")) {
            items.add(new Item(scalar(item.path("id")).orElse(""), scalar(item.path("type")).orElse(""), item));
        }
        return List.copyOf(items);
    }

    List<Item> items(String type) {
        return items().stream().filter(item -> item.type().equals(type)).toList();
    }

    /** The 1-based file line of the first front-matter line that contains the text, or line 1. */
    int lineOf(String text) {
        for (int index = 0; index < lines.size(); index++) {
            if (lines.get(index).contains(text)) {
                return index + 1;
            }
        }
        return 1;
    }

    /** A string, number or boolean as text; anything else, a missing key included, is empty. */
    static Optional<String> scalar(JsonNode node) {
        if (node.isString()) {
            return Optional.of(node.stringValue());
        }
        return node.isNumber() || node.isBoolean() ? Optional.of(node.toString()) : Optional.empty();
    }

    private static int closingFence(Path lesson, List<String> fileLines) {
        if (!fileLines.isEmpty() && fileLines.getFirst().strip().equals(FENCE)) {
            for (int index = 1; index < fileLines.size(); index++) {
                if (fileLines.get(index).strip().equals(FENCE)) {
                    return index;
                }
            }
        }
        throw new IllegalArgumentException(lesson + " line 1: a lesson starts with front-matter between two "
                + FENCE + " lines. Add them around the lesson's id, title and items.");
    }

    private static JsonNode parse(Path lesson, List<String> yamlLines) {
        JsonNode tree;
        try {
            tree = YAML.readTree(String.join("\n", yamlLines));
        } catch (JacksonException invalid) {
            // The YAML text starts on file line 2, after the opening fence.
            int line = Math.max(1, invalid.getLocation().getLineNr()) + 1;
            throw new IllegalArgumentException(lesson + " line " + line + ": the front-matter is not valid YAML: "
                    + invalid.getOriginalMessage(), invalid);
        }
        if (tree == null || !tree.isObject()) {
            throw new IllegalArgumentException(lesson + " line 2: the front-matter must be a map of keys such as "
                    + "id and items.");
        }
        return tree;
    }
}

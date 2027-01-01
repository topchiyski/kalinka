package academy.testkit;

import academy.testkit.DocsChecker.Finding;
import academy.testkit.LessonPage.Kind;
import academy.testkit.LessonPage.Line;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every Mermaid block of the course passes a syntax check (TEST-CONDITION-CONTENT-11): its first
 * line names a diagram type, its brackets and double quotes balance, and each line of a flowchart
 * is a node, an edge or a directive. It is a syntax check, not Mermaid's own parser; the links of
 * the same pages stay with the documentation gate.
 */
class MermaidParseTest {

    /** One Mermaid block: its page, the line of its opening fence and the lines inside the fences. */
    record Block(Path page, int fence, List<Line> lines) {
    }

    /** A bracket that is open, and the line that opened it. */
    private record Opened(char bracket, int line) {
    }

    /** Mermaid's documented diagram types; no document of this repository lists them. */
    static final List<String> DIAGRAM_TYPES = List.of("flowchart", "graph", "sequenceDiagram", "classDiagram",
            "stateDiagram", "stateDiagram-v2", "erDiagram", "journey", "gantt", "pie", "mindmap", "timeline");
    static final Set<String> FLOWCHARTS = Set.of("flowchart", "graph");
    static final Set<String> DIRECTIVES = Set.of("subgraph", "end", "classDef", "class", "style", "linkStyle",
            "click", "direction");
    static final Pattern QUOTED = Pattern.compile("\"[^\"]*\"");
    static final Pattern ARROW = Pattern.compile("--|==|-\\.");
    static final Pattern NODE = Pattern.compile("[A-Za-z0-9_]+\\s*[\\[({].*");
    static final String OPENING = "[({";
    static final String CLOSING = "])}";

    @Test
    @TestCase("TEST-CONDITION-CONTENT-11")
    void theCourseHasMermaidBlocks() {
        assertThat(courseBlocks()).as("Mermaid blocks under courses/").isNotEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-11")
    void everyMermaidBlockOfTheCoursePassesTheSyntaxCheck() {
        assertThat(courseBlocks().stream().flatMap(block -> findings(block).stream()).toList())
                .as("Mermaid syntax findings under courses/").isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-11")
    void aBlockWithEveryKindOfFlowchartLinePasses(@TempDir Path folder) throws IOException {
        Block block = onlyBlock(page(folder, """
                flowchart LR
                  %% a comment
                  A["start (here)"]
                  B((round)) --- C{choice}
                  A -->|yes| B
                  subgraph S["a group"]
                    direction TB
                    C -.-> D[done]
                  end
                  classDef warm fill:#f96
                  class A warm
                  style B stroke:#333
                """));

        assertThat(findings(block)).as("findings for a good flowchart").isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-11")
    void anUnknownDiagramTypeIsReported(@TempDir Path folder) throws IOException {
        Block block = onlyBlock(page(folder, """
                flowchar TD
                  A --> B
                """));

        assertThat(findings(block)).singleElement().asString().contains("flowchar");
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-11")
    void aBracketThatIsNeverClosedIsReported(@TempDir Path folder) throws IOException {
        Block block = onlyBlock(page(folder, """
                flowchart LR
                  A["start" --> B
                """));

        assertThat(findings(block)).singleElement().asString().contains("[");
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-11")
    void anOddNumberOfDoubleQuotesIsReported(@TempDir Path folder) throws IOException {
        Block block = onlyBlock(page(folder, """
                sequenceDiagram
                  T->>S: say "hello
                """));

        assertThat(findings(block)).singleElement().asString().contains("double quotes");
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-11")
    void aFlowchartLineThatIsNoNodeEdgeOrDirectiveIsReported(@TempDir Path folder) throws IOException {
        Block block = onlyBlock(page(folder, """
                flowchart TD
                  A --> B
                  this is not mermaid
                """));

        assertThat(findings(block)).singleElement().asString().contains("this is not mermaid");
    }

    private static List<Finding> findings(Block block) {
        List<Line> body = block.lines().stream().filter(line -> !line.text().isBlank()).toList();
        if (body.isEmpty()) {
            return List.of(finding(block.page(), block.fence(), "the Mermaid block is empty. Start it with a "
                    + "diagram type such as flowchart."));
        }
        List<Finding> findings = new ArrayList<>();
        String type = firstWord(body.getFirst().text());
        if (!DIAGRAM_TYPES.contains(type)) {
            findings.add(finding(block.page(), body.getFirst().number(), "the Mermaid block starts with \"" + type
                    + "\", which is not a diagram type. Start it with one such as flowchart or sequenceDiagram."));
        }
        findings.addAll(unbalanced(block.page(), body));
        if (FLOWCHARTS.contains(type)) {
            findings.addAll(strayFlowchartLines(block.page(), body.subList(1, body.size())));
        }
        return List.copyOf(findings);
    }

    private static List<Finding> unbalanced(Path page, List<Line> body) {
        long quotes = body.stream()
                .mapToLong(line -> line.text().chars().filter(character -> character == '"').count()).sum();
        if (quotes % 2 != 0) {
            // Unpaired quotes hide where a label ends, so the brackets are not counted then.
            return List.of(finding(page, body.getFirst().number(), "the Mermaid block has an odd number of double "
                    + "quotes, so one label is never closed."));
        }
        Deque<Opened> open = new ArrayDeque<>();
        for (Line line : body) {
            for (char character : QUOTED.matcher(line.text()).replaceAll("\"\"").toCharArray()) {
                if (OPENING.indexOf(character) >= 0) {
                    open.push(new Opened(character, line.number()));
                } else if (CLOSING.indexOf(character) >= 0) {
                    Opened last = open.poll();
                    if (last == null || OPENING.indexOf(last.bracket()) != CLOSING.indexOf(character)) {
                        return List.of(finding(page, line.number(),
                                "\"" + character + "\" closes no bracket that is open here."));
                    }
                }
            }
        }
        return open.stream().map(opened -> finding(page, opened.line(), "the \"" + opened.bracket()
                + "\" opened here is never closed.")).toList();
    }

    private static List<Finding> strayFlowchartLines(Path page, List<Line> lines) {
        List<Finding> findings = new ArrayList<>();
        for (Line line : lines) {
            String text = line.text().strip();
            boolean directive = text.startsWith("%%") || DIRECTIVES.contains(firstWord(text));
            boolean edge = ARROW.matcher(QUOTED.matcher(text).replaceAll("\"\"")).find();
            if (!directive && !edge && !NODE.matcher(text).matches()) {
                findings.add(finding(page, line.number(), "\"" + text + "\" is not a node, an edge or a directive of "
                        + "a flowchart."));
            }
        }
        return List.copyOf(findings);
    }

    private static String firstWord(String text) {
        return text.strip().split("\\s+")[0];
    }

    private static Finding finding(Path page, int line, String message) {
        return new Finding("TEST-CONDITION-CONTENT-11", page.getFileName() + ":" + line, message);
    }

    private static List<Block> courseBlocks() {
        Path root = RepoRoot.find();
        return DocsChecker.repositoryFiles(root).stream()
                .filter(file -> root.relativize(file).toString().replace('\\', '/').startsWith("courses/"))
                .filter(file -> file.getFileName().toString().endsWith(".md"))
                .flatMap(file -> blocks(file).stream())
                .toList();
    }

    private static List<Block> blocks(Path page) {
        List<Block> blocks = new ArrayList<>();
        List<Line> lines = LessonPage.read(page).lines();
        for (int index = 0; index < lines.size(); index++) {
            if (lines.get(index).kind() == Kind.FENCE && lines.get(index).text().strip().equals("```mermaid")) {
                int end = index + 1;
                while (end < lines.size() && lines.get(end).kind() == Kind.CODE) {
                    end++;
                }
                blocks.add(new Block(page, lines.get(index).number(), List.copyOf(lines.subList(index + 1, end))));
            }
        }
        return List.copyOf(blocks);
    }

    private static Block onlyBlock(Path page) {
        List<Block> blocks = blocks(page);
        assertThat(blocks).as("Mermaid blocks in the fixture page").hasSize(1);
        return blocks.getFirst();
    }

    private static Path page(Path folder, String diagram) throws IOException {
        return Files.writeString(folder.resolve("page.md"), "# A page\n\n```mermaid\n" + diagram + "```\n");
    }
}

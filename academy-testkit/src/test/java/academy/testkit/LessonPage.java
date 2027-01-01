package academy.testkit;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Markdown of a lesson or solution page, line by line, with each line's kind, so a lint rule
 * can tell prose from headings, code, tables and quotes. Line numbers are the file's, front-matter
 * included.
 */
record LessonPage(Path file, List<Line> lines) {

    enum Kind { FRONT_MATTER, FENCE, CODE, HEADING, TABLE, QUOTE, LIST, TEXT, BLANK }

    record Line(int number, String text, Kind kind) {

        boolean isProse() {
            return kind == Kind.TEXT || kind == Kind.LIST;
        }

        /** Text a learner reads: everything but code, fences, front-matter and blank lines. */
        boolean isReadable() {
            return isProse() || kind == Kind.HEADING || kind == Kind.TABLE || kind == Kind.QUOTE;
        }

        int headingLevel() {
            return kind == Kind.HEADING ? text.indexOf(' ') : 0;
        }

        /** Whether this is a heading whose text, after the hashes, is the label alone or the label and a ":". */
        boolean isHeadingLabeled(String label) {
            if (kind != Kind.HEADING) {
                return false;
            }
            String heading = headingText(this);
            return heading.equals(label) || heading.startsWith(label + ":");
        }
    }

    /** A heading and the lines under it, up to the next heading of the same or a higher level. */
    record Section(Line heading, List<Line> lines) {

        int proseWords() {
            return lines.stream().filter(Line::isProse).mapToInt(line -> words(withoutMarkup(line.text()))).sum();
        }

        /** Top-level bullet items: lines that start with "- " or "* " in the first column. */
        List<Line> bullets() {
            return lines.stream().filter(line -> line.text().startsWith("- ") || line.text().startsWith("* ")).toList();
        }

        boolean hasLineStartingWith(String start) {
            return lines.stream().anyMatch(line -> line.text().strip().startsWith(start));
        }
    }

    /** A paragraph or one list item: the prose a sentence rule reads, with its first line. */
    record Unit(Line first, String text) {
    }

    private static final Pattern HEADING = Pattern.compile("^#{1,6} ");
    private static final Pattern LIST_ITEM = Pattern.compile("^\\s*(?:[-*]|\\d+\\.)\\s");
    private static final Pattern INLINE_CODE = Pattern.compile("`[^`]*`");
    private static final Pattern LINK = Pattern.compile("!?\\[([^\\]]*)\\]\\([^)]*\\)");
    private static final Pattern LINK_TARGET = Pattern.compile("\\]\\(([^)\\s#]+)(?:#[^)]*)?\\)");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]");

    static LessonPage read(Path file) {
        return new LessonPage(file, classify(DocsChecker.lines(file)));
    }

    /** The first heading whose text, after the hashes, starts with the given words. */
    Optional<Section> section(String headingStart) {
        return sections().stream().filter(section -> headingText(section.heading()).startsWith(headingStart))
                .findFirst();
    }

    /** Every heading's section, in page order. */
    List<Section> sections() {
        List<Section> sections = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            Line heading = lines.get(index);
            if (heading.kind() == Kind.HEADING) {
                int end = index + 1;
                while (end < lines.size() && !closes(lines.get(end), heading)) {
                    end++;
                }
                sections.add(new Section(heading, List.copyOf(lines.subList(index + 1, end))));
            }
        }
        return List.copyOf(sections);
    }

    /** The first section whose heading is labeled with the label: "Exercise 1" never matches "Exercise 10". */
    Optional<Section> sectionLabeled(String label) {
        return sections().stream().filter(section -> section.heading().isHeadingLabeled(label)).findFirst();
    }

    /** The last heading above the given line. */
    Optional<Line> headingBefore(Line line) {
        return lines.stream().filter(above -> above.kind() == Kind.HEADING && above.number() < line.number())
                .reduce((_, later) -> later);
    }

    /** The first H1 line. */
    Optional<Line> title() {
        return lines.stream().filter(line -> line.headingLevel() == 1).findFirst();
    }

    /** Relative link targets of the page, without anchors, in page order. */
    Set<String> links() {
        Set<String> targets = new LinkedHashSet<>();
        for (Line line : lines) {
            if (line.isReadable()) {
                Matcher target = LINK_TARGET.matcher(line.text());
                while (target.find()) {
                    targets.add(target.group(1));
                }
            }
        }
        return targets;
    }

    /** Paragraphs and list items, without the Resources section: the prose that sentence rules read. */
    List<Unit> proseUnits() {
        Set<Line> skipped = section("Resources").map(section -> Set.copyOf(section.lines())).orElse(Set.of());
        List<Unit> units = new ArrayList<>();
        List<Line> current = new ArrayList<>();
        for (Line line : lines) {
            boolean prose = line.isProse() && !skipped.contains(line);
            boolean continues = prose && line.kind() == Kind.TEXT && !current.isEmpty();
            if (!continues && !current.isEmpty()) {
                units.add(unitOf(current));
                current.clear();
            }
            if (prose) {
                current.add(line);
            }
        }
        if (!current.isEmpty()) {
            units.add(unitOf(current));
        }
        return List.copyOf(units);
    }

    private static Unit unitOf(List<Line> lines) {
        return new Unit(lines.getFirst(), String.join(" ", lines.stream().map(Line::text).toList()));
    }

    /** The heading's text after its hashes. */
    static String headingText(Line heading) {
        return heading.text().substring(heading.headingLevel() + 1).strip();
    }

    /** The text without its inline code and link targets: what a learner reads as words. */
    static String withoutCode(String text) {
        return LINK.matcher(INLINE_CODE.matcher(text).replaceAll(" ")).replaceAll("$1");
    }

    /** Prose without inline code, link targets and emphasis markers; inline code becomes one word. */
    static String withoutMarkup(String text) {
        String plain = INLINE_CODE.matcher(text).replaceAll("code");
        plain = LINK.matcher(plain).replaceAll("$1");
        return plain.replace("**", "").replace("*", "").replaceFirst("^\\s*(?:[-*]|\\d+\\.)\\s", "");
    }

    /** Whitespace-separated tokens that hold a letter or a digit. */
    static int words(String text) {
        int count = 0;
        for (String token : text.strip().split("\\s+")) {
            if (WORD.matcher(token).find()) {
                count++;
            }
        }
        return count;
    }

    private static boolean closes(Line line, Line heading) {
        return line.kind() == Kind.HEADING && line.headingLevel() <= heading.headingLevel();
    }

    private static List<Line> classify(List<String> texts) {
        List<Line> classified = new ArrayList<>();
        boolean frontMatter = !texts.isEmpty() && texts.getFirst().strip().equals("---");
        boolean fenced = false;
        for (int index = 0; index < texts.size(); index++) {
            String text = texts.get(index);
            Kind kind;
            if (frontMatter) {
                kind = Kind.FRONT_MATTER;
                frontMatter = index == 0 || !text.strip().equals("---");
            } else if (text.strip().startsWith("```")) {
                kind = Kind.FENCE;
                fenced = !fenced;
            } else if (fenced) {
                kind = Kind.CODE;
            } else {
                kind = kindOf(text);
            }
            classified.add(new Line(index + 1, text, kind));
        }
        return List.copyOf(classified);
    }

    private static Kind kindOf(String text) {
        String stripped = text.strip();
        if (stripped.isEmpty()) {
            return Kind.BLANK;
        }
        if (HEADING.matcher(text).find()) {
            return Kind.HEADING;
        }
        if (stripped.startsWith("|")) {
            return Kind.TABLE;
        }
        if (stripped.startsWith(">")) {
            return Kind.QUOTE;
        }
        return LIST_ITEM.matcher(text).find() ? Kind.LIST : Kind.TEXT;
    }
}

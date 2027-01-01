package academy.testkit.naming;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A Markdown file split line by line into its prose, its code spans and its fenced blocks. Each list
 * has one entry per line; a part a line does not have is empty there. Fence lines count as fenced.
 */
record MarkdownText(List<String> prose, List<String> codeSpans, List<String> fenced) {

    private static final Pattern FENCE = Pattern.compile("\\s*(```|~~~)");
    private static final Pattern CODE_SPAN = Pattern.compile("(`+)(.+?)\\1");

    static MarkdownText of(List<String> lines) {
        List<String> prose = new ArrayList<>();
        List<String> codeSpans = new ArrayList<>();
        List<String> fenced = new ArrayList<>();
        String openFence = "";
        for (String line : lines) {
            Matcher fence = FENCE.matcher(line);
            boolean fenceLine = fence.lookingAt() && (openFence.isEmpty() || fence.group(1).equals(openFence));
            if (fenceLine) {
                openFence = openFence.isEmpty() ? fence.group(1) : "";
            }
            if (fenceLine || !openFence.isEmpty()) {
                prose.add("");
                codeSpans.add("");
                fenced.add(line);
                continue;
            }
            prose.add(CODE_SPAN.matcher(line).replaceAll(" "));
            codeSpans.add(spansOf(line));
            fenced.add("");
        }
        return new MarkdownText(List.copyOf(prose), List.copyOf(codeSpans), List.copyOf(fenced));
    }

    private static String spansOf(String line) {
        StringBuilder spans = new StringBuilder();
        Matcher span = CODE_SPAN.matcher(line);
        while (span.find()) {
            spans.append(span.group(2)).append(' ');
        }
        return spans.toString();
    }
}

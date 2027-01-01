package academy.testkit.naming;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * One short form or old term the plain names check found: the file or folder, the line (0 for a
 * name), where it stands, the text as written and what to write instead.
 */
record Finding(String path, int line, FindingKind kind, String text, String advice) {

    /** The findings as one text: a count per kind and text, then each finding on its own line. */
    static String report(List<Finding> findings) {
        // AssertJ prints at most 1,000 elements of a list, so the findings go into one string that it prints whole.
        Map<String, Long> counts = findings.stream().collect(Collectors.groupingBy(
                finding -> finding.kind().label() + " \"" + finding.text() + "\"", TreeMap::new,
                Collectors.counting()));
        String summary = counts.entrySet().stream().map(entry -> entry.getKey() + " " + entry.getValue() + "\n")
                .collect(Collectors.joining());
        String each = findings.stream().map(finding -> finding + "\n").collect(Collectors.joining());
        return summary + each;
    }

    @Override
    public String toString() {
        return path + ":" + line + ": " + kind.label() + " \"" + text + "\": " + advice;
    }
}

package academy.testkit.coderules;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * One break of a Java rule: the file from the repository root, the line where the break starts (0 for the whole
 * file), the kind of break and what stands there.
 */
record Finding(String path, long line, FindingKind kind, String detail) {

    /** The findings as one text: a count per module and kind, then each finding on its own line. */
    static String report(List<Finding> findings) {
        // AssertJ prints at most 1,000 elements of a list, so the findings go into one string that it prints whole.
        Map<String, Long> counts = findings.stream().collect(Collectors.groupingBy(
                finding -> finding.module() + " " + finding.kind(), TreeMap::new, Collectors.counting()));
        String summary = counts.entrySet().stream()
                .map(entry -> entry.getKey() + " " + entry.getValue() + "\n")
                .collect(Collectors.joining());
        String each = findings.stream().map(finding -> finding + "\n").collect(Collectors.joining());
        return summary + each;
    }

    /** The module or top folder the file sits in, such as academy-core or courses/api-rest-assured. */
    String module() {
        String[] segments = path.split("/");
        if (segments[0].equals("courses") && segments.length > 1) {
            return segments[0] + "/" + segments[1];
        }
        return segments[0];
    }

    @Override
    public String toString() {
        return path + ":" + line + ": " + kind + ": " + detail;
    }
}

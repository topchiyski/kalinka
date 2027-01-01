package academy.restassured.content;

import academy.core.event.Verdict;
import academy.restassured.content.GradedRunner.BugVerdict;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * One item of the Results page, read from the body of GET /api/progress, the answer the page is made
 * from: the item, the attempts, the last status and, per planted bug, its ID, its verdict, whether it
 * is hidden and its hint. It keeps nothing the page does not show.
 */
record PageRow(String item, long attempts, String lastStatus, List<BugVerdict> bugs) {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    PageRow {
        bugs = List.copyOf(bugs);
    }

    /** The row of {@code item} in a progress body, or empty while the page has no row for it. */
    static Optional<PageRow> of(String progress, String item) {
        for (JsonNode row : JSON.readTree(progress).path("items")) {
            if (item.equals(text(row, "item"))) {
                return Optional.of(rowOf(row));
            }
        }
        return Optional.empty();
    }

    private static PageRow rowOf(JsonNode row) {
        List<BugVerdict> bugs = new ArrayList<>();
        for (JsonNode bug : row.path("lastBugs")) {
            bugs.add(new BugVerdict(text(bug, "id"), Verdict.valueOf(text(bug, "verdict")),
                    bug.path("hidden").booleanValue(), hintOf(bug)));
        }
        return new PageRow(text(row, "item"), row.path("attempts").longValue(), text(row, "lastStatus"), bugs);
    }

    private static Optional<String> hintOf(JsonNode bug) {
        // The page shows a hint only when the bug has one that is not empty.
        return Optional.ofNullable(bug.get("hint")).filter(JsonNode::isString).map(JsonNode::stringValue)
                .filter(hint -> !hint.isEmpty());
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString()) {
            throw new IllegalArgumentException("The progress body has no text field " + field + " in " + node);
        }
        return value.stringValue();
    }
}

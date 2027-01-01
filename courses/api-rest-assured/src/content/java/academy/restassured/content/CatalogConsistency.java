package academy.restassured.content;

import academy.restassured.content.BugCatalog.Row;
import academy.shelf.bug.PlantedBug;
import academy.testkit.FrontMatter;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The checks that keep the planted-bug catalog, the Shelf bug registry, the list of bugs the
 * Shelf does not serve yet and the lesson front-matter in step. Each check returns what it found as
 * messages; an empty list means the sources agree.
 */
final class CatalogConsistency {

    private static final int MIN_BUGS = 3;
    private static final int MIN_FINAL_PROJECT_BUGS = 4;

    private CatalogConsistency() {
    }

    /**
     * TEST-CONDITION-CONTENT-13: the catalog's IDs are the registry's IDs plus the listed IDs, and no ID is in both.
     */
    static List<String> idsApart(BugCatalog catalog, List<PlantedBug> registry, UnservedList unserved) {
        Set<String> catalogued = catalog.rows().stream().map(Row::id).collect(Collectors.toSet());
        Set<String> registered = registry.stream().map(PlantedBug::id).collect(Collectors.toSet());
        List<String> findings = new ArrayList<>();
        for (PlantedBug bug : registry) {
            if (!catalogued.contains(bug.id())) {
                findings.add(bug.id() + " is in the Shelf bug registry but not in the catalog. Add its catalog row.");
            }
        }
        for (UnservedList.Entry entry : unserved.entries()) {
            if (!catalogued.contains(entry.key())) {
                findings.add(where(unserved, entry) + entry.key() + " is not in the catalog. Delete the line.");
            } else if (registered.contains(entry.key())) {
                findings.add(where(unserved, entry) + "the Shelf implements " + entry.key() + " now. Delete the line.");
            }
        }
        for (Row row : catalog.rows()) {
            if (!registered.contains(row.id()) && !unserved.keys().contains(row.id())) {
                findings.add(row.id() + " (catalog line " + row.line() + ") is not in the Shelf bug registry and not in "
                        + unserved.file().getFileName() + ". Implement it, or add the line \"" + row.id() + " "
                        + row.item() + "\".");
            }
        }
        return List.copyOf(findings);
    }

    /**
     * TEST-CONDITION-CONTENT-13: each bug the Shelf implements has the item, the hidden flag and the hint of
     * its catalog row.
     */
    static List<String> registeredAsCatalogued(BugCatalog catalog, List<PlantedBug> registry) {
        List<String> findings = new ArrayList<>();
        for (PlantedBug bug : registry) {
            Optional<Row> row = catalog.row(bug.id());
            if (row.isEmpty()) {
                continue;
            }
            if (!row.get().item().equals(bug.item())) {
                findings.add(bug.id() + " grades " + bug.item() + " in the Shelf, but " + row.get().item()
                        + " in the catalog (line " + row.get().line() + "). Make them the same.");
            }
            if (row.get().hidden() != bug.hidden()) {
                findings.add(bug.id() + " is " + hiddenText(bug.hidden()) + " in the Shelf, but "
                        + hiddenText(row.get().hidden()) + " in the catalog (line " + row.get().line() + "). Make them the same.");
            }
            if (!row.get().hint().equals(bug.hint())) {
                findings.add(bug.id() + " shows the hint \"" + bug.hint().orElse("") + "\" in the Shelf, but the catalog "
                        + "(line " + row.get().line() + ") says \"" + row.get().hint().orElse("") + "\". Make them the same.");
            }
        }
        return List.copyOf(findings);
    }

    /** TEST-CONDITION-CONTENT-13: each listed bug names the item of its catalog row. */
    static List<String> listedAsCatalogued(BugCatalog catalog, UnservedList unserved) {
        List<String> findings = new ArrayList<>();
        for (UnservedList.Entry entry : unserved.entries()) {
            catalog.row(entry.key()).filter(row -> !row.item().equals(entry.item())).ifPresent(row ->
                    findings.add(where(unserved, entry) + entry.key() + " is listed under " + entry.item()
                            + ", but the catalog (line " + row.line() + ") gives it " + row.item() + "."));
        }
        return List.copyOf(findings);
    }

    /** TEST-CONDITION-CONTENT-13: each item's front-matter counts equal its named and hidden catalog rows. */
    static List<String> frontMatterCounts(BugCatalog catalog, List<FrontMatter> lessons) {
        List<String> findings = new ArrayList<>();
        Set<String> listed = new LinkedHashSet<>();
        for (FrontMatter lesson : lessons) {
            for (FrontMatter.Item item : lesson.items()) {
                listed.add(item.id());
                List<Row> rows = catalog.rowsOf(item.id());
                long named = rows.stream().filter(row -> !row.hidden()).count();
                long hiddenRows = rows.size() - named;
                int visibleBugs = count(item.values().path("visibleBugs"));
                int hiddenBugs = count(item.values().path("hiddenBugs"));
                if (visibleBugs != named || hiddenBugs != hiddenRows) {
                    findings.add(lesson.file().getFileName() + ": " + item.id() + " has visibleBugs " + visibleBugs
                            + " and hiddenBugs " + hiddenBugs + " in the front-matter, but " + named + " named and "
                            + hiddenRows + " hidden rows in the catalog. Make the counts match the catalog.");
                }
            }
        }
        catalog.rows().stream().map(Row::item).distinct().filter(item -> !listed.contains(item))
                .forEach(item -> findings.add(item + " has catalog rows, but no lesson lists it in its front-matter."));
        return List.copyOf(findings);
    }

    /** TEST-CONDITION-CONTENT-22: each catalog row says where its bug comes from. */
    static List<String> origins(BugCatalog catalog) {
        return catalog.rows().stream().filter(row -> row.origin().isBlank())
                .map(row -> "catalog line " + row.line() + ": " + row.id() + " has no origin sentence. Say which human "
                        + "mistake produces the bug.")
                .toList();
    }

    /**
     * TEST-CONDITION-CONTENT-07: an exercise has at least 3 bugs; a final project item has at least 4, all hidden.
     */
    static List<String> bugsPerExercise(BugCatalog catalog, List<FrontMatter> lessons) {
        List<String> findings = new ArrayList<>();
        for (FrontMatter lesson : lessons) {
            for (FrontMatter.Item item : lesson.items()) {
                if (item.type().equals("exercise")) {
                    exerciseFinding(item, catalog.rowsOf(item.id())).ifPresent(findings::add);
                }
            }
        }
        return List.copyOf(findings);
    }

    private static Optional<String> exerciseFinding(FrontMatter.Item item, List<Row> rows) {
        if (!item.finalProject()) {
            return rows.size() >= MIN_BUGS ? Optional.empty()
                    : Optional.of(item.id() + " has " + rows.size() + " bugs in the catalog. An exercise needs at "
                            + "least " + MIN_BUGS + ".");
        }
        if (rows.size() < MIN_FINAL_PROJECT_BUGS) {
            return Optional.of(item.id() + " is a final project item with " + rows.size() + " bugs in the catalog. "
                    + "A final project item needs at least " + MIN_FINAL_PROJECT_BUGS + ".");
        }
        return rows.stream().filter(row -> !row.hidden()).findFirst()
                .map(row -> item.id() + " is a final project item, but " + row.id() + " (catalog line " + row.line()
                        + ") is not hidden. Every bug of the final project is hidden.");
    }

    private static String where(UnservedList unserved, UnservedList.Entry entry) {
        return unserved.file().getFileName() + " line " + entry.line() + ": ";
    }

    private static String hiddenText(boolean hidden) {
        return hidden ? "hidden" : "not hidden";
    }

    private static int count(JsonNode node) {
        return node.isIntegralNumber() ? node.intValue() : 0;
    }
}

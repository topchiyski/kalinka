package academy.server.shelf;

import academy.shelf.bug.PlantedBug;
import academy.testkit.RepoRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * GET /shelf/bugs?item=: the planted bugs of an item in catalog order, with id, hidden and the
 * hint of a visible bug. The planted-bug catalog itself is the oracle.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BugListingTest {

    static final Path CATALOG = Path.of("courses", "api-rest-assured", "authoring", "planted-bug-catalog.md");
    static final Path UNSERVED = Path.of("courses", "api-rest-assured", "src", "content", "resources",
            "unserved-bugs.txt");
    static final Pattern ROW = Pattern.compile("^\\| `(lesson-0[1-8]-[a-z0-9-]+)` \\| `([a-z0-9/-]+)` "
            + "\\| [^|]+ \\| [^|]+ \\| [^|]+ \\| ([^|]+) \\| (yes|no) \\|$");

    /** One catalog row of a planted bug the Shelf serves. */
    record CatalogRow(String id, String item, String hint, boolean hidden) {
    }

    @TempDir
    static Path home;

    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    static List<CatalogRow> servedRows() throws Exception {
        // A catalog row is served unless the course lists it as not served yet.
        Set<String> unserved = Files.readAllLines(RepoRoot.find().resolve(UNSERVED), StandardCharsets.UTF_8).stream()
                .filter(line -> !line.isBlank() && !line.startsWith("#"))
                .map(line -> line.split(" ")[0])
                .collect(Collectors.toSet());
        List<CatalogRow> rows = new ArrayList<>();
        for (String line : Files.readAllLines(RepoRoot.find().resolve(CATALOG), StandardCharsets.UTF_8)) {
            Matcher row = ROW.matcher(line);
            if (row.matches() && !unserved.contains(row.group(1))) {
                rows.add(new CatalogRow(row.group(1), row.group(2), row.group(3).strip(), row.group(4).equals("yes")));
            }
        }
        return rows;
    }

    JsonNode listing(String item, Optional<String> selector) throws Exception {
        HttpResponse<String> response = new ShelfContract(port, selector).get("/shelf/bugs?item=" + item, null);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).get().asString().startsWith("application/json");
        JsonNode body = ShelfContract.JSON.readTree(response.body());
        assertThat(body.getNodeType()).as("the JSON type of the listing").hasToString("ARRAY");
        return body;
    }

    static List<String> ids(JsonNode listing) {
        List<String> ids = new ArrayList<>();
        listing.forEach(bug -> ids.add(bug.get("id").stringValue()));
        return ids;
    }

    @Test
    void theRegistryHoldsTheRowsOfTheServedLessons() throws Exception {
        List<CatalogRow> rows = servedRows();

        assertThat(rows).as("rows of the served bugs read from the catalog").hasSize(62);
        assertThat(Arrays.stream(PlantedBug.values())
                .map(bug -> new CatalogRow(bug.id(), bug.item(), bug.hint().orElse("(none)"), bug.hidden()))
                .toList()).isEqualTo(rows);
    }

    @Test
    void theListingOfAnItemFollowsTheCatalogWithTheHintOfVisibleBugsOnly() throws Exception {
        JsonNode listing = listing("rest-assured/01-first-request/exercise-1", Optional.empty());

        List<CatalogRow> expected = servedRows().stream()
                .filter(row -> row.item().equals("rest-assured/01-first-request/exercise-1")).toList();
        assertThat(ids(listing)).isEqualTo(expected.stream().map(CatalogRow::id).toList());
        for (int index = 0; index < expected.size(); index++) {
            JsonNode bug = listing.get(index);
            CatalogRow row = expected.get(index);
            assertThat(bug.get("hidden").booleanValue()).as("hidden of %s", row.id()).isEqualTo(row.hidden());
            if (row.hidden()) {
                assertThat(ShelfContract.names(bug)).as("fields of hidden %s", row.id())
                        .isEqualTo(Set.of("id", "hidden"));
            } else {
                assertThat(ShelfContract.names(bug)).isEqualTo(Set.of("id", "hidden", "hint"));
                assertThat(bug.get("hint").stringValue()).isEqualTo(row.hint());
            }
        }
    }

    @Test
    void theBadVersusGoodPairHasItsTwoBugs() throws Exception {
        assertThat(ids(listing("rest-assured/01-first-request/bad-and-good-example-1", Optional.empty())))
                .containsExactly("lesson-01-book-get-500", "lesson-01-book-get-text-plain");
    }

    @Test
    void anItemWithoutBugsHasAnEmptyListing() throws Exception {
        assertThat(ids(listing("rest-assured/99-no-such-lesson/exercise-1", Optional.empty()))).isEmpty();
    }

    @Test
    void theListingIsTheSameUnderEveryPlantedBug() throws Exception {
        String correct = listing("rest-assured/01-first-request/exercise-1", Optional.empty()).toString();

        for (PlantedBug bug : PlantedBug.values()) {
            assertThat(listing("rest-assured/01-first-request/exercise-1", Optional.of(bug.id())).toString())
                    .as("under %s", bug.id())
                    .isEqualTo(correct);
        }
    }
}

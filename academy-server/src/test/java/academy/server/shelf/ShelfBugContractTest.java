package academy.server.shelf;

import academy.shelf.bug.PlantedBug;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Path;
import java.util.Optional;

import static academy.server.shelf.ShelfContract.assertError;

/**
 * Each planted bug changes exactly the behavior the planted-bug catalog documents and nothing else
 * (TEST-CONDITION-SHELF-02), and an unknown bug ID never falls back to the bug-free Shelf (TEST-CONDITION-SHELF-03).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ShelfBugContractTest {

    @TempDir
    static Path home;

    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    @TestCase("TEST-CONDITION-SHELF-02")
    @ParameterizedTest
    @EnumSource(PlantedBug.class)
    void aPlantedBugChangesItsDocumentedBehaviorAndNothingElse(PlantedBug bug) throws Exception {
        ShelfContract.assertThePlantedBug(port, bug);
    }

    @TestCase("TEST-CONDITION-SHELF-03")
    @Test
    void anUnknownBugIdIsAnswered400OnEveryShelfPathAndNeverFallsBackToTheCorrectBuild() throws Exception {
        ShelfContract.assertAnUnknownBugIsRefused(port);
    }

    @Test
    void aBlankBugIdIsUnknownToo() throws Exception {
        ShelfContract contract = new ShelfContract(port, Optional.of(" "));

        assertError(contract.get("/shelf/books/1", null), 400, "UNKNOWN_BUG");
    }
}

package academy.server.shelf;

import academy.shelf.http.ShelfHttpServer;
import academy.shelf.bug.PlantedBug;
import academy.testkit.TestCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.net.URI;

/**
 * The Shelf on the JDK HTTP server against the same {@link ShelfContract} as the Kalinka server:
 * the bug-free Shelf (TEST-CONDITION-SHELF-01), each planted bug (TEST-CONDITION-SHELF-02) and an unknown bug ID
 * (TEST-CONDITION-SHELF-03). A test JVM without the server grades against this one, so it must keep the same contract.
 */
class InProcessShelfContractTest {

    final ShelfHttpServer shelf = ShelfHttpServer.start();
    final int port = URI.create(shelf.baseUrl()).getPort();

    @AfterEach
    void stop() {
        shelf.close();
    }

    @TestCase("TEST-CONDITION-SHELF-01")
    @Test
    void correctBuildMatchesTheShelfContract() throws Exception {
        ShelfContract.assertTheCorrectBuild(port);
    }

    @TestCase("TEST-CONDITION-SHELF-01")
    @Test
    @DisplayName("POST /shelf/books with \"Authorization: <the admin token>\" and no \"Bearer \""
            + " answers 401 UNAUTHENTICATED")
    void aTokenWithoutTheBearerSchemeIsUnauthenticated() throws Exception {
        ShelfContract.assertATokenWithoutBearerIsUnauthenticated(port);
    }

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
}

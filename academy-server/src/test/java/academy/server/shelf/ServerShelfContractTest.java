package academy.server.shelf;

import academy.testkit.TestCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Path;

/**
 * The bug-free Shelf against its contract (grading-engine spec TEST-CONDITION-SHELF-01).
 * The checks for the books, the orders, reset and tokens live in {@link ShelfContract}, which reads the seed
 * rows and users from the spec itself.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServerShelfContractTest {

    @TempDir
    static Path home;

    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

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
}

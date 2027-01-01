package academy.junit.archfixture;

import academy.server.standin.ServerStandIn;
import academy.shelf.standin.ShelfStandIn;

/**
 * Breaks TEST-CONDITION-ARCHITECTURE-03: a class of the test JVM side that needs the server and the Shelf. Never run.
 */
public class ReachesTheServerAndTheShelf {

    Object server() {
        return new ServerStandIn();
    }

    Object shelf() {
        return new ShelfStandIn();
    }
}

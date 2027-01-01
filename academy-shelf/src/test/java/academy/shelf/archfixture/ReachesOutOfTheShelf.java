package academy.shelf.archfixture;

import academy.server.standin.ServerStandIn;
import org.springframework.standin.FrameworkStandIn;

/** Breaks TEST-CONDITION-ARCHITECTURE-06: a Shelf class that needs the server and a web framework. Never run. */
public class ReachesOutOfTheShelf {

    Object server() {
        return new ServerStandIn();
    }

    Object framework() {
        return new FrameworkStandIn();
    }
}

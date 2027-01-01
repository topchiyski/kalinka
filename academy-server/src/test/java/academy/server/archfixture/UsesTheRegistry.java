package academy.server.archfixture;

import academy.shelf.bug.PlantedBug;

/**
 * Breaks TEST-CONDITION-ARCHITECTURE-10: a server class that depends on the Shelf's registry of planted bugs. Never run.
 */
public class UsesTheRegistry {

    Object bug() {
        return PlantedBug.LESSON_01_HIDDEN_BUG_1;
    }
}

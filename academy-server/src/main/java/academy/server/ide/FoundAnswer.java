package academy.server.ide;

import java.util.Objects;

/**
 * One IDE in the answer to {@code GET /api/ide/found}. It never holds the program's path.
 *
 * @param id      the short ID the server made for the program
 * @param ide     the IDE's short name, intellij or vscode
 * @param name    the IDE's display name
 * @param running true when the IDE runs now
 */
record FoundAnswer(String id, String ide, String name, boolean running) {

    FoundAnswer {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(ide, "ide");
        Objects.requireNonNull(name, "name");
    }

    static FoundAnswer of(FoundIde found) {
        return new FoundAnswer(found.id(), found.ide().id(), found.ide().displayName(), found.running());
    }
}

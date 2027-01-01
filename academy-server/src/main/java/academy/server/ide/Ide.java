package academy.server.ide;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** An IDE Kalinka can open a course file in, with the short name a request and an answer use for it. */
enum Ide {

    INTELLIJ("intellij", "IntelliJ IDEA"),
    VSCODE("vscode", "Visual Studio Code");

    private final String id;
    private final String displayName;

    Ide(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    /** The IDE a request names by its short name; empty for any other text. */
    static Optional<Ide> withId(String id) {
        return Arrays.stream(values()).filter(ide -> ide.id.equals(id)).findFirst();
    }

    /**
     * The arguments that open {@code file} at {@code line}: the line only, never a column. The file is an absolute
     * path, so it starts with a drive letter or "/" and the IDE never reads it as an option.
     */
    List<String> arguments(Path file, int line) {
        return switch (this) {
            case INTELLIJ -> List.of("--line", String.valueOf(line), file.toString());
            case VSCODE -> List.of("--goto", file + ":" + line);
        };
    }

    String id() {
        return id;
    }

    String displayName() {
        return displayName;
    }
}

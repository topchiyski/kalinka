package academy.server.ide;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * The root folders of the install places on this computer, read once: a fixed folder such as /opt, or a folder the
 * environment names, such as the program files folder.
 *
 * @param folders each root's folder, by its name: the fixed folder itself or an environment variable's name; a root
 *                this computer lacks is missing
 */
record InstallRoots(Map<String, Path> folders) {

    private static final String FIXED_FOLDER_START = "/";

    InstallRoots {
        folders = Map.copyOf(folders);
    }

    /** The roots among {@code names}: a name starting with "/" is that folder, any other the path its variable sets. */
    static InstallRoots read(Collection<String> names, Function<String, String> environment) {
        Map<String, Path> folders = new HashMap<>();
        for (String name : names) {
            String setting = name.startsWith(FIXED_FOLDER_START) ? name : environment.apply(name);
            if (setting != null && !setting.isBlank()) {
                validPath(setting).ifPresent(folder -> folders.put(name, folder));
            }
        }
        return new InstallRoots(folders);
    }

    Optional<Path> folder(String name) {
        return Optional.ofNullable(folders.get(name));
    }

    private static Optional<Path> validPath(String setting) {
        try {
            return Optional.of(Path.of(setting));
        } catch (InvalidPathException invalid) {
            // A root that is not a path holds no IDE.
            return Optional.empty();
        }
    }
}

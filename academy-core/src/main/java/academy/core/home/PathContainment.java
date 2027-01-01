package academy.core.home;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Resolves a name inside the academy home and refuses anything that could lead out of it.
 * It throws {@link IllegalArgumentException} (threat THREAT-04, SECURITY-06) for a blank name, a {@code ..}
 * segment (either slash, on every OS), an absolute or drive-relative name, the home itself, and a
 * symbolic link that leads out of the home (real paths are compared).
 */
public final class PathContainment {

    private static final Pattern SEPARATORS = Pattern.compile("[/\\\\]");

    private PathContainment() {
    }

    /** {@code home/name}, absolute and normalized, guaranteed to stay inside {@code home}. */
    public static Path resolveInside(Path home, String name) {
        Objects.requireNonNull(home, "home");
        if (name == null || name.isBlank()) {
            throw refused(name, "it is empty");
        }
        for (String segment : SEPARATORS.split(name)) {
            if (segment.equals("..")) {
                throw refused(name, "it contains ..");
            }
        }
        if (name.startsWith("/") || name.startsWith("\\")) {
            throw refused(name, "it is an absolute path");
        }
        Path relative;
        try {
            relative = home.getFileSystem().getPath(name);
        } catch (InvalidPathException _) {
            throw refused(name, "it is not a valid path");
        }
        if (relative.isAbsolute() || relative.getRoot() != null) {
            throw refused(name, "it is an absolute path");
        }
        Path base = home.toAbsolutePath().normalize();
        Path target = base.resolve(relative).normalize();
        if (target.equals(base) || !target.startsWith(base)) {
            throw refused(name, "it does not name something inside the home");
        }
        if (!realPath(target).startsWith(realPath(base))) {
            throw refused(name, "a symbolic link leads out of the home");
        }
        return target;
    }

    /** The real path of the longest existing part of {@code path}, with the rest appended. */
    static Path realPath(Path path) {
        Deque<Path> missing = new ArrayDeque<>();
        Path existing = path;
        while (existing != null && !Files.exists(existing)) {
            missing.push(existing.getFileName());
            existing = existing.getParent();
        }
        if (existing == null) {
            return path;
        }
        Path real;
        try {
            real = existing.toRealPath();
        } catch (IOException unresolvable) {
            throw new UncheckedIOException("Cannot resolve the real path of " + existing, unresolvable);
        }
        while (!missing.isEmpty()) {
            real = real.resolve(missing.pop());
        }
        return real;
    }

    private static IllegalArgumentException refused(String name, String reason) {
        return new IllegalArgumentException("Kalinka refused the name \"" + name + "\" inside the academy home: "
                + reason);
    }
}

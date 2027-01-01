package academy.server.diagnose;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Optional;

/**
 * One folder the bundle may read from. A file is read only when its real path, with every link followed, lies inside
 * the folder, and it is read from that real path, never from the link it was found by.
 */
final class AllowedRoot {

    /** A file's text, and whether only its last part was read. */
    record FileText(String text, boolean cut) {
    }

    private final Path root;
    private final Masker masker;

    private AllowedRoot(Path root, Masker masker) {
        this.root = root;
        this.masker = masker;
    }

    /**
     * The folder {@code parts} below the real path of {@code base}. The parts are joined, not resolved, so a link
     * among them leads every file found through it outside the root.
     */
    static AllowedRoot under(Path base, Masker masker, String... parts) {
        Path real;
        try {
            real = base.toRealPath();
        } catch (IOException unresolvable) {
            throw new BundleFailed("could not find the real path of " + masker.mask(base.toString()) + " ("
                    + unresolvable.getClass().getSimpleName() + "); check that the folder exists, then run the"
                    + " command again.", unresolvable);
        }
        Path folder = real;
        for (String part : parts) {
            folder = folder.resolve(part);
        }
        return new AllowedRoot(folder, masker);
    }

    /** The folder itself, as a real path. */
    Path folder() {
        return root;
    }

    /** The real path of {@code candidate} when it lies inside this folder; empty when it lies outside. */
    Optional<Path> realPathOf(Path candidate) {
        Path real;
        try {
            real = candidate.toRealPath();
        } catch (IOException unresolvable) {
            throw new BundleFailed("could not find the real path of " + masker.mask(candidate.toString()) + " ("
                    + unresolvable.getClass().getSimpleName() + "); remove the broken link or the file, then run the"
                    + " command again.", unresolvable);
        }
        return real.startsWith(root) ? Optional.of(real) : Optional.empty();
    }

    /** The size of a file found by {@link #realPathOf}. */
    long size(Path realPath) {
        try {
            return Files.size(realPath);
        } catch (IOException unreadable) {
            throw unreadable(realPath, unreadable);
        }
    }

    /**
     * The last {@code most} bytes of a file found by {@link #realPathOf}, as UTF-8 text. The file is opened without
     * following a link, and its real path is checked again once it is open, so a file swapped behind a link after
     * the first check is never read.
     */
    FileText read(Path realPath, long most) {
        try (InputStream in = Files.newInputStream(realPath, LinkOption.NOFOLLOW_LINKS)) {
            if (!realPath.toRealPath().equals(realPath)) {
                throw new BundleFailed(masker.mask(realPath.toString()) + " changed while the bundle was made; run the"
                        + " command again.");
            }
            long skipped = Math.max(0, Files.size(realPath) - most);
            in.skipNBytes(skipped);
            byte[] bytes = in.readNBytes((int) Math.min(most, Integer.MAX_VALUE));
            return new FileText(new String(bytes, StandardCharsets.UTF_8), skipped > 0);
        } catch (IOException failed) {
            throw unreadable(realPath, failed);
        }
    }

    private BundleFailed unreadable(Path realPath, IOException failed) {
        return new BundleFailed("could not read " + masker.mask(realPath.toString()) + " ("
                + failed.getClass().getSimpleName() + "); close the program that holds it, or move it away, then run"
                + " the command again.", failed);
    }
}

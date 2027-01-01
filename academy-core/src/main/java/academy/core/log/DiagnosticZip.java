package academy.core.log;

import academy.core.home.AcademyHome;
import academy.core.home.PathContainment;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Writes a diagnostic bundle into the academy home's diagnostics folder as one zip, all or nothing. The entries go to a
 * temporary file first, which gets its final name only after the last entry is written and is deleted on any failure;
 * a bundle never replaces an existing file.
 */
public final class DiagnosticZip {

    /** The folder inside the academy home that holds the bundles. */
    public static final String FOLDER = "diagnostics";

    // One part of a name: letters, digits, dot, dash and underscore, and never "." or "..".
    private static final Pattern PART = Pattern.compile("[A-Za-z0-9_-][A-Za-z0-9._-]*");
    private static final int MOST_NAMES = 100;

    /**
     * One file of the bundle, by its name inside the bundle's top folder and its text.
     *
     * @param name a relative name with "/" between folders; never absolute, never ".."
     * @param text the file's content, written as UTF-8
     */
    public record Entry(String name, String text) {

        /** Refuses a name that could lead out of the bundle's top folder. */
        public Entry {
            Objects.requireNonNull(text, "text");
            if (name == null || !isRelativeName(name)) {
                throw new IllegalArgumentException("A bundle entry needs a relative name of plain parts joined by"
                        + " \"/\", found \"" + name + "\"; use letters, digits, \".\", \"-\" and \"_\" only.");
            }
        }
    }

    private DiagnosticZip() {
    }

    /**
     * Writes the entries under one top folder named {@code name}, into {@code name}.zip in the home's diagnostics
     * folder, or {@code name}-2.zip and so on when that file exists, and returns the zip's path.
     */
    public static Path write(AcademyHome home, String name, List<Entry> entries) throws IOException {
        if (!PART.matcher(name).matches()) {
            throw new IllegalArgumentException("A bundle needs a plain name of letters, digits, \".\", \"-\" and \"_\","
                    + " found \"" + name + "\".");
        }
        Path folder = PathContainment.resolveInside(home.path(), FOLDER);
        Files.createDirectories(folder);
        Path temporary = Files.createTempFile(folder, name, ".part");
        try {
            writeEntries(temporary, name, entries);
            return moveToAFreeName(temporary, folder, name);
        } finally {
            // After the move the temporary file is gone; after a failure this removes the partial zip.
            Files.deleteIfExists(temporary);
        }
    }

    private static void writeEntries(Path zip, String top, List<Entry> entries) throws IOException {
        try (OutputStream file = Files.newOutputStream(zip); ZipOutputStream out = new ZipOutputStream(file)) {
            for (Entry entry : entries) {
                out.putNextEntry(new ZipEntry(top + "/" + entry.name()));
                out.write(entry.text().getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
    }

    private static Path moveToAFreeName(Path temporary, Path folder, String name) throws IOException {
        for (int number = 1; number <= MOST_NAMES; number++) {
            Path target = folder.resolve(number == 1 ? name + ".zip" : name + "-" + number + ".zip");
            try {
                return Files.move(temporary, target);
            } catch (FileAlreadyExistsException taken) {
                // Another bundle has this name, perhaps from a run in the same second: try the next number.
            }
        }
        throw new FileAlreadyExistsException(folder.resolve(name + ".zip").toString(), null,
                "every name up to " + name + "-" + MOST_NAMES + ".zip is taken; move the old bundles away and run"
                        + " the command again");
    }

    private static boolean isRelativeName(String name) {
        for (String part : name.split("/", -1)) {
            if (!PART.matcher(part).matches()) {
                return false;
            }
        }
        return true;
    }
}

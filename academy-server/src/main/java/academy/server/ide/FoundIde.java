package academy.server.ide;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * An IDE program the finder found on this computer now. Its program path stays in the server: an answer carries
 * only the short ID, the IDE and whether it runs.
 *
 * @param program the program's real path
 * @param running true when a process runs this program now
 */
record FoundIde(Ide ide, Path program, boolean running) {

    private static final int ID_LENGTH = 8;

    FoundIde {
        Objects.requireNonNull(ide, "ide");
        Objects.requireNonNull(program, "program");
    }

    /** A short ID for this program: the first 8 hexadecimal digits of the SHA-256 of its path. */
    String id() {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(program.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, ID_LENGTH);
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("every Java runtime has SHA-256, but this one has not", missing);
        }
    }
}

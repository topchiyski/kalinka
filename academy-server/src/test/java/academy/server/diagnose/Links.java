package academy.server.diagnose;

import org.junit.jupiter.api.Assumptions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Makes the links the diagnose tests need. Windows without developer mode refuses a symbolic link to a user who is
 * not an administrator, so a folder link falls back to a junction, which any user may make; when neither can be made
 * the test is skipped and says why.
 */
final class Links {

    private Links() {
    }

    /** Makes {@code link} lead to the folder {@code target}: a symbolic link, or on Windows a junction. */
    static void toFolder(Path link, Path target) throws IOException, InterruptedException {
        String refusal;
        try {
            Files.createSymbolicLink(link, target);
            return;
        } catch (UnsupportedOperationException | FileSystemException refused) {
            refusal = refused.toString();
        }
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
            Process mklink = new ProcessBuilder("cmd.exe", "/c", "mklink", "/J", link.toString(), target.toString())
                    .redirectErrorStream(true).start();
            String output = new String(mklink.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            if (mklink.waitFor() == 0 && Files.isDirectory(link)) {
                return;
            }
            refusal += "; mklink /J answered: " + output;
        }
        Assumptions.abort("this OS user can make neither a symbolic link nor a junction here: " + refusal);
    }

    /** Makes {@code link} a symbolic link to the file {@code target}, or skips the test when the OS refuses. */
    static void toFile(Path link, Path target) throws IOException {
        try {
            Files.createSymbolicLink(link, target);
        } catch (UnsupportedOperationException | FileSystemException refused) {
            Assumptions.abort("this OS user cannot make a symbolic link to a file here (Windows makes no junction"
                    + " to a file): " + refused);
        }
    }
}

package academy.archfixture;

import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Breaks TEST-CONDITION-ARCHITECTURE-05 and TEST-CONDITION-ARCHITECTURE-07: a controller that writes a file. Never run.
 * It lives outside {@code academy.server} so the server's component scan never registers it in a test context.
 */
@RestController
public class ControllerThatWritesAFile {

    void write(Path file) throws IOException {
        Files.writeString(file, "progress");
    }
}

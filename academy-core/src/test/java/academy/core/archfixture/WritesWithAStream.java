package academy.core.archfixture;

import java.io.FileOutputStream;
import java.io.IOException;

/** ArchUnit fixture: a class outside academy.core.log that opens a FileOutputStream. Never run. */
public final class WritesWithAStream {

    private WritesWithAStream() {
    }

    static void write(String path) throws IOException {
        try (FileOutputStream out = new FileOutputStream(path, true)) {
            out.write('\n');
        }
    }
}

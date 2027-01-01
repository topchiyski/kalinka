package academy.testkit;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** The committed golden log and expected model are exactly what GoldenLogGenerator writes. */
class GoldenLogTest {

    @Test
    void committedFilesMatchTheGenerator() throws IOException {
        GoldenLogGenerator.Golden golden = GoldenLogGenerator.generate();
        Path folder = RepoRoot.find().resolve(GoldenLogGenerator.FOLDER);

        assertThat(Files.readString(folder.resolve(GoldenLogGenerator.LOG), StandardCharsets.UTF_8))
                .as("regenerate with GoldenLogGenerator.main").isEqualTo(golden.log());
        assertThat(Files.readString(folder.resolve(GoldenLogGenerator.EXPECTED), StandardCharsets.UTF_8))
                .as("regenerate with GoldenLogGenerator.main").isEqualTo(golden.expected());
    }

    @Test
    void theLogHasAHeaderAndExactly1000Events() {
        String[] lines = GoldenLogGenerator.generate().log().split("\n");
        assertThat(lines).hasSize(1 + GoldenLogGenerator.EVENTS);
        assertThat(lines[0]).contains("\"type\":\"fixture.header\"");
        assertThat(lines[1 + GoldenLogGenerator.RESET_AT]).contains("\"type\":\"progress.reset\"");
    }
}

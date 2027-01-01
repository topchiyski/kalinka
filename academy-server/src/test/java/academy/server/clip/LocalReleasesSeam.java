package academy.server.clip;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.io.IOException;
import java.nio.file.Path;

/** Gives a server under test a server on this computer in place of GitHub, so its download never goes online. */
@TestConfiguration(proxyBeanMethods = false)
public class LocalReleasesSeam {

    /** The releases the test fills; they stop with the server under test. */
    @Bean
    LocalReleases localReleases() throws IOException {
        return LocalReleases.start();
    }

    /** The fetcher the server uses in place of its own. */
    @Bean
    @Primary
    ClipFetcher localFetcher(LocalReleases releases, @Value("${academy.clips.folder}") String folder) {
        return releases.fetcher(Path.of(folder));
    }
}

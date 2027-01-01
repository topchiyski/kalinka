package academy.server.catalog;

import academy.core.redact.Redactor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * The lesson catalog, read once at startup from the clone the server runs in. The clone is found from
 * {@code academy.repository} when it is set, otherwise from the working folder, which the launcher sets to the clone.
 */
@Configuration(proxyBeanMethods = false)
public class CatalogConfig {

    /** The folder to look for the clone from; a test sets it to start a server from another copy. */
    public static final String REPOSITORY = "academy.repository";

    private static final Logger LOG = LoggerFactory.getLogger(CatalogConfig.class);
    private static final Redactor REDACTOR = Redactor.forCurrentUser();

    /** The catalog of the clone; a lesson that cannot be read is skipped with a warning. */
    @Bean
    public LessonCatalog lessonCatalog(Environment environment) {
        LessonCatalog catalog = LessonCatalog.read(start(environment), CatalogConfig::warn);
        LOG.info("lesson catalog: {} lessons", catalog.lessons().size());
        return catalog;
    }

    private static Path start(Environment environment) {
        Path workingFolder = Path.of(System.getProperty("user.dir"));
        String repository = environment.getProperty(REPOSITORY, "");
        if (repository.isBlank()) {
            return workingFolder;
        }
        try {
            return Path.of(repository.strip());
        } catch (InvalidPathException invalid) {
            LOG.warn("Kalinka: ignoring {}: \"{}\" is not a valid path ({}); reading the lessons from {}", REPOSITORY,
                    REDACTOR.redact(repository.strip()), invalid.getReason(),
                    REDACTOR.redact(workingFolder.toString()));
            return workingFolder;
        }
    }

    // A lesson's warning names its file; the user's home part becomes "~".
    private static void warn(String warning) {
        LOG.warn("{}", REDACTOR.redact(warning));
    }
}

package academy.server;

import academy.core.home.AcademyHome;
import academy.core.home.AcademyHomeResolver;
import academy.server.diagnose.DiagnoseCommand;
import academy.server.shelf.ShelfConfiguration;
import org.slf4j.bridge.SLF4JBridgeHandler;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Import;

import java.util.ArrayList;
import java.util.List;

/**
 * The Kalinka server, on 127.0.0.1:8080 (technical design section 5).
 * It runs event ingestion, the progress API, the live stream, the localhost guard and the Shelf
 * system under test, which lives in academy-shelf and comes in only through the {@code @Import}
 * of its configuration. With the first argument "diagnose" it builds a diagnostic bundle instead and starts no Spring.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@Import(ShelfConfiguration.class)
public class AcademyServerApplication {

    private static final String LOGBACK_CONFIGURATION = "logback.configurationFile";

    /**
     * Starts the server, or runs the diagnose command and exits with its code; the launcher runs it with the clone as
     * the working folder. The academy home is resolved here, before the first log line, so kalinka.log goes to the
     * home's logs folder from the start.
     */
    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals(DiagnoseCommand.NAME)) {
            System.exit(diagnose(List.of(args).subList(1, args.length)));
        }
        // Only the log folder is needed here, before the first logger exists, and the JDK's console would show a
        // warning with its home path. HomeConfig resolves the home again inside Spring and logs each warning once.
        useLogFolderOf(AcademyHomeResolver.fromRuntime(_ -> { }).resolve());
        SpringApplication.run(AcademyServerApplication.class, args);
    }

    // Logback reads the file-only configuration because it is set before the first logger exists, and the JDK's own
    // logging goes to it too, so the person sees the command's lines and no log line.
    private static int diagnose(List<String> arguments) {
        System.setProperty(LOGBACK_CONFIGURATION, DiagnoseCommand.LOGGING);
        List<String> homeWarnings = new ArrayList<>();
        AcademyHome home = AcademyHomeResolver.fromRuntime(homeWarnings::add).resolve();
        useLogFolderOf(home);
        SLF4JBridgeHandler.removeHandlersForRootLogger();
        SLF4JBridgeHandler.install();
        homeWarnings.forEach(new HomeWarningLog());
        return DiagnoseCommand.forThisComputer(home).run(arguments);
    }

    private static void useLogFolderOf(AcademyHome home) {
        if (System.getProperty(LogFolder.PROPERTY) == null) {
            System.setProperty(LogFolder.PROPERTY, LogFolder.in(home).toString());
        }
    }
}

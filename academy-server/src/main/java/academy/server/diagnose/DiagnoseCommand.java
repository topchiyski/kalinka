package academy.server.diagnose;

import academy.core.console.LearnerConsole;
import academy.core.home.AcademyHome;
import academy.core.log.DiagnosticZip;
import academy.core.log.DiagnosticZip.Entry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * {@code ./academy diagnose}: builds a bundle a person can look at and send with a bug report, the setup bundle by
 * default and the grade dispute bundle with {@code --grade}. It writes one zip in the academy home's diagnostics
 * folder, or nothing at all when a file cannot be read, and it sends nothing.
 */
public final class DiagnoseCommand {

    /** The server's first argument that runs this command instead of the server. */
    public static final String NAME = "diagnose";
    /** Logback's configuration in this mode: the masked log file and no console. */
    public static final String LOGGING = "diagnose-logback.xml";

    static final int EXIT_OK = 0;
    static final int EXIT_FAILED = 1;
    static final String USAGE = "Kalinka: use ./academy diagnose for a setup bundle, or ./academy diagnose --grade for"
            + " a grade dispute bundle (academy.cmd instead of ./academy on Windows).";
    static final String NO_CLONE = "Kalinka: diagnose needs the Kalinka folder. Run ./academy diagnose in the clone"
            + " (academy.cmd diagnose on Windows).";
    static final String NOTICE = "/diagnose/grade-dispute-notice.txt";
    static final String SENT_NOTHING = "Kalinka sent nothing. Open the zip and look inside before you send it to"
            + " anyone.";

    private static final Logger LOG = LoggerFactory.getLogger(DiagnoseCommand.class);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
            .withZone(ZoneOffset.UTC);

    private final AcademyHome home;
    private final Optional<Path> clone;
    private final Masker masker;
    private final EnvironmentReport environment;
    private final LearnerQuestion question;
    private final Clock clock;
    private final Consumer<String> console;

    DiagnoseCommand(AcademyHome home, Optional<Path> clone, Masker masker, EnvironmentReport environment,
                    LearnerQuestion question, Clock clock, Consumer<String> console) {
        this.home = home;
        this.clone = clone;
        this.masker = masker;
        this.environment = environment;
        this.question = question;
        this.clock = clock;
        this.console = console;
    }

    /** The command on this computer: the clone from the launcher's property, answers from the terminal. */
    public static DiagnoseCommand forThisComputer(AcademyHome home) {
        return new DiagnoseCommand(home, RepositoryProperty.clone(System::getProperty), Masker.forThisComputer(),
                EnvironmentReport.forThisComputer(), LearnerQuestion.onTheTerminal(), Clock.systemUTC(),
                LearnerConsole::show);
    }

    /** Runs the command with the arguments after "diagnose" and returns its exit code: 0 for a bundle, else 1. */
    public int run(List<String> arguments) {
        Optional<BundleKind> kind = BundleKind.of(arguments);
        if (kind.isEmpty()) {
            console.accept(USAGE);
            return EXIT_FAILED;
        }
        if (clone.isEmpty()) {
            console.accept(NO_CLONE);
            return EXIT_FAILED;
        }
        try {
            write(kind.get(), clone.get());
            return EXIT_OK;
        } catch (BundleFailed failed) {
            LOG.warn("diagnose made no bundle", failed);
            console.accept("Kalinka made no bundle: " + failed.getMessage());
            return EXIT_FAILED;
        }
    }

    private void write(BundleKind kind, Path cloneRoot) {
        if (kind == BundleKind.GRADE) {
            notice().lines().forEach(console);
        }
        List<Entry> entries = new BundleContents(home.path(), cloneRoot, masker, environment, question, console)
                .collect(kind);
        Path zip = zip("kalinka-" + kind.word() + "-" + STAMP.format(clock.instant()), entries);
        LOG.info("diagnose wrote a {} bundle with {} files", kind.word(), entries.size());
        console.accept("Kalinka made a " + kind.description() + " bundle with these files:");
        entries.forEach(entry -> console.accept("  " + entry.name()));
        console.accept("Bundle: " + masker.mask(zip.toString()));
        console.accept(SENT_NOTHING);
    }

    private Path zip(String name, List<Entry> entries) {
        try {
            return DiagnosticZip.write(home, name, entries);
        } catch (IOException failed) {
            throw new BundleFailed("could not write the zip in "
                    + masker.mask(home.path().resolve(DiagnosticZip.FOLDER).toString()) + " ("
                    + masker.mask(String.valueOf(failed.getMessage())) + "); check that the folder can be written,"
                    + " then run the command again.", failed);
        }
    }

    // The notice of the grade dispute bundle, printed before the zip is written; the guide quotes it word for word.
    static String notice() {
        try (InputStream in = DiagnoseCommand.class.getResourceAsStream(NOTICE)) {
            if (in == null) {
                throw new IllegalStateException("the server jar has no " + NOTICE + "; build Kalinka again");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new BundleFailed("could not read the notice " + NOTICE + " in the server jar; build Kalinka again,"
                    + " then run the command again.", unreadable);
        }
    }
}

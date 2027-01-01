package academy.core.home;

import academy.core.Warnings;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * Finds the academy home by the first match of technical design 6.1. It tries the system property,
 * the environment variable, {@code academy.local.properties} at the repository root, then the default;
 * it never throws for a missing file or folder, and the home it returns is always absolute and normalized.
 */
public final class AcademyHomeResolver {

    public static final String PROPERTY = "academy.home";
    public static final String ENVIRONMENT_VARIABLE = "ACADEMY_HOME";
    public static final String LOCAL_PROPERTIES = "academy.local.properties";

    /**
     * Everything the resolver reads, so tests never touch the real runtime.
     *
     * @param systemProperty   system property lookup, returns null when absent
     * @param environment      environment variable lookup, returns null when absent
     * @param workingDirectory where the JVM started
     * @param userHome         where the default {@code .kalinka/profiles/default} goes
     */
    public record Inputs(UnaryOperator<String> systemProperty, UnaryOperator<String> environment,
                         Path workingDirectory, Path userHome) {
        public Inputs {
            Objects.requireNonNull(systemProperty, "systemProperty");
            Objects.requireNonNull(environment, "environment");
            Objects.requireNonNull(workingDirectory, "workingDirectory");
            Objects.requireNonNull(userHome, "userHome");
        }
    }

    private final Inputs inputs;
    private final Consumer<String> warnings;

    public AcademyHomeResolver(Inputs inputs, Consumer<String> warnings) {
        this.inputs = Objects.requireNonNull(inputs, "inputs");
        this.warnings = Objects.requireNonNull(warnings, "warnings");
    }

    /** The only place that reads the real system properties and environment. */
    public static AcademyHomeResolver fromRuntime() {
        return fromRuntime(Warnings.systemLogger());
    }

    /** The resolver of the real runtime, with its warnings handed to {@code warnings} instead of the logger. */
    public static AcademyHomeResolver fromRuntime(Consumer<String> warnings) {
        Inputs runtime = new Inputs(System::getProperty, System::getenv,
                Path.of(System.getProperty("user.dir")), Path.of(System.getProperty("user.home")));
        return new AcademyHomeResolver(runtime, warnings);
    }

    /**
     * The first source with a non-blank value. A relative value resolves against the working
     * directory, or against the repository root for the properties file. A value that is not a
     * valid path gives one warning and the next source is tried; a properties file that cannot be
     * read or has no value gives the default and one warning naming the file. The file uses
     * {@link Properties} syntax, so a backslash is an escape: write {@code C:/x} or {@code C:\\x}.
     */
    public AcademyHome resolve() {
        Path workingDirectory = inputs.workingDirectory().toAbsolutePath().normalize();

        Optional<Path> fromProperty = valueAsPath(inputs.systemProperty().apply(PROPERTY), workingDirectory,
                "system property " + PROPERTY);
        if (fromProperty.isPresent()) {
            return new AcademyHome(fromProperty.get(), AcademyHome.Source.SYSTEM_PROPERTY);
        }
        Optional<Path> fromEnvironment = valueAsPath(inputs.environment().apply(ENVIRONMENT_VARIABLE), workingDirectory,
                "environment variable " + ENVIRONMENT_VARIABLE);
        if (fromEnvironment.isPresent()) {
            return new AcademyHome(fromEnvironment.get(), AcademyHome.Source.ENVIRONMENT);
        }
        Optional<Path> fromFile = findRepoRoot(workingDirectory).flatMap(this::fromLocalProperties);
        if (fromFile.isPresent()) {
            return new AcademyHome(fromFile.get(), AcademyHome.Source.LOCAL_PROPERTIES);
        }
        return new AcademyHome(defaultHome(), AcademyHome.Source.DEFAULT);
    }

    private Path defaultHome() {
        return inputs.userHome().resolve(".kalinka").resolve("profiles").resolve("default")
                .toAbsolutePath().normalize();
    }

    /** The nearest folder from {@code start} up, itself included, that contains a {@code .mvn} folder. */
    public static Optional<Path> findRepoRoot(Path start) {
        for (Path dir = start; dir != null; dir = dir.getParent()) {
            if (Files.isDirectory(dir.resolve(".mvn"))) {
                return Optional.of(dir);
            }
        }
        return Optional.empty();
    }

    private Optional<Path> fromLocalProperties(Path repoRoot) {
        Path file = repoRoot.resolve(LOCAL_PROPERTIES);
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException | IllegalArgumentException unreadable) {
            warnings.accept("Kalinka: cannot read " + file + " (" + unreadable + "); using the default academy home "
                    + defaultHome());
            return Optional.empty();
        }
        String value = properties.getProperty(PROPERTY);
        if (value == null || value.isBlank()) {
            warnings.accept("Kalinka: " + file + " has no " + PROPERTY + " value; using the default academy home "
                    + defaultHome());
            return Optional.empty();
        }
        return valueAsPath(value, repoRoot, PROPERTY + " in " + file);
    }

    private Optional<Path> valueAsPath(String value, Path base, String where) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(base.resolve(value.strip()).toAbsolutePath().normalize());
        } catch (InvalidPathException invalid) {
            warnings.accept("Kalinka: ignoring " + where + ": \"" + value.strip() + "\" is not a valid path ("
                    + invalid.getReason() + ")");
            return Optional.empty();
        }
    }
}

// The Kalinka launcher. ./academy and academy.cmd find Java and run this file as a
// single-file source program from the repository root:
//
//   java tools/launcher/Academy.java                 build if needed, start the server, open the browser
//   java tools/launcher/Academy.java --no-browser    the same without opening the browser
//   java tools/launcher/Academy.java --self-test     check this clone end to end (COMPATIBILITY-01,
//                                                    TEST-CONDITION-ISOLATION-03)
//   java tools/launcher/Academy.java diagnose        build if needed, then make a setup bundle to send with a
//                                                    bug report (docs/diagnostic-bundle.md)
//   java tools/launcher/Academy.java diagnose --grade   the same for a grade dispute bundle
//
// The diagnose mode runs the server jar with the argument "diagnose" and the clone in the system property
// academy.repository, which is the only way the command finds the clone. When the build fails it makes no bundle
// and prints where the build output is, with the user's home shown as "~".
//
// ./academy and academy.cmd check the Java version first, with one fast JVM call, so an old JDK
// gets the JDK message without compiling this file. run() keeps its own check as a backstop for
// a JDK whose version the scripts cannot read. It uses only language features and APIs of JDK 21,
// so even then a learner on an older LTS gets the JDK message below instead of a compile error.
// No stack trace ever reaches the console: every failure prints one line naming the step that
// failed. Every line goes through LearnerConsole, which also appends it, with a UTC time and a
// level, to target/academy-launcher.log in the clone once the clone is found.
//
// Exit codes: 0 ok, 1 a step failed, 2 port 8080 already in use (default mode only; --self-test
// counts a busy port as a failed step and exits 1), 3 Java is older than 25.

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Starts Kalinka or checks a clone end to end; the comment above names the modes and the exit codes. */
public final class Academy {

    static final String JDK_MESSAGE = "Kalinka needs JDK 25. In IntelliJ: File > Project Structure > SDK > "
            + "Download JDK, version 25. Then run this command again.";
    static final int REQUIRED_JAVA = 25;
    static final int PORT = 8080;
    static final String BASE = "http://127.0.0.1:" + PORT;
    static final String PUBLIC_URL = "http://localhost:" + PORT;
    static final Duration HEALTH_LIMIT = Duration.ofSeconds(60);
    static final Duration EVENT_LIMIT = Duration.ofSeconds(5);
    /** How the zero state of GET /api/progress starts; the fields after it are the course totals and only grow. */
    static final String ZERO_PROGRESS_START = "{\"items\":[],\"counts\":{\"events\":0,\"items\":0},";
    static final String SELF_TEST_ITEM = "rest-assured/01-first-request/example-1";
    static final String SELF_TEST_TEST = "FirstRequestExamplesTest#existingBookReturns200";
    static final String DIAGNOSE = "diagnose";
    /** The system property that tells the server where the clone is. */
    static final String REPOSITORY_PROPERTY = "academy.repository";
    static final String FAILED_BUILD_GUIDE = "See docs/diagnostic-bundle.md, section \"When the build fails\", for what"
            + " to send instead.";

    static final int EXIT_OK = 0;
    static final int EXIT_FAILED = 1;
    static final int EXIT_PORT_IN_USE = 2;
    static final int EXIT_JDK = 3;

    // A step failed; the message names it and is printed as one line.
    private static final class StepFailure extends RuntimeException {
        private static final long serialVersionUID = 1L;

        StepFailure(String message) {
            super(message, null, false, false);
        }
    }

    // The launcher's one console writer: each line on the console, and in the launcher log once the clone is found.
    private static final class LearnerConsole {

        private static volatile Path log;

        private LearnerConsole() {
        }

        static void logTo(Path root) {
            log = root.resolve("target").resolve("academy-launcher.log");
        }

        static void show(String line) {
            System.out.println(line);
            append("INFO", line);
        }

        static void warn(String line) {
            System.out.println(line);
            append("WARN", line);
        }

        private static void append(String level, String line) {
            Path file = log;
            if (file == null) {
                return;
            }
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, Instant.now() + " " + level + " " + line + System.lineSeparator(),
                        StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException unwritable) {
                // The console line is already shown; a launcher log that cannot be written never stops Kalinka.
            }
        }
    }

    private static volatile Process server;
    private static volatile boolean stopping;
    private static HttpClient client;

    private Academy() {
    }

    /** Runs the mode the arguments name and exits with its code; a failure prints one line, never a stack trace. */
    public static void main(String[] args) {
        int code;
        try {
            code = run(args);
        } catch (StepFailure failure) {
            LearnerConsole.warn("Kalinka: " + failure.getMessage());
            code = EXIT_FAILED;
        } catch (Throwable unexpected) { // the launcher boundary: one line on the console, never a stack trace
            LearnerConsole.warn("Kalinka stopped on an unexpected problem: " + describe(unexpected));
            code = EXIT_FAILED;
        }
        System.exit(code);
    }

    static int run(String[] args) throws Exception {
        if (Runtime.version().feature() < REQUIRED_JAVA) {
            LearnerConsole.warn(JDK_MESSAGE);
            return EXIT_JDK;
        }
        if (args.length > 0 && args[0].equals(DIAGNOSE)) {
            Path root = repositoryRoot();
            LearnerConsole.logTo(root);
            return diagnose(root, List.of(args).subList(1, args.length));
        }
        boolean selfTestAsked = false;
        boolean noBrowser = false;
        for (String arg : args) {
            switch (arg) {
                case "--self-test" -> selfTestAsked = true;
                case "--no-browser" -> noBrowser = true;
                default -> {
                    LearnerConsole.warn("Kalinka: unknown option " + arg + ". Use ./academy, ./academy --no-browser,"
                            + " ./academy --self-test or ./academy diagnose.");
                    return EXIT_FAILED;
                }
            }
        }
        Path root = repositoryRoot();
        LearnerConsole.logTo(root);
        if (selfTestAsked) {
            return selfTest(root);
        }
        return start(root, noBrowser || headless() ? Academy::showUrl : Academy::openBrowser);
    }

    /** The folder this was started from, which must be a Kalinka clone (./academy and academy.cmd change to it). */
    static Path repositoryRoot() {
        Path root = Path.of("").toAbsolutePath().normalize();
        if (!Files.isDirectory(root.resolve(".mvn")) || !Files.isRegularFile(root.resolve("pom.xml"))
                || !Files.isRegularFile(root.resolve("tools").resolve("launcher").resolve("Academy.java"))) {
            throw new StepFailure("find the Kalinka folder: start it with ./academy or academy.cmd from the clone");
        }
        return root;
    }

    static int start(Path root, Consumer<String> showPage) throws Exception {
        if (portAnswers()) {
            LearnerConsole.warn("Port " + PORT + " is in use: stop the other program, or stop the Kalinka that is"
                    + " already running.");
            return EXIT_PORT_IN_USE;
        }
        Path jar = buildIfNeeded(root);
        Path log = serverLog(root);
        stopServerOnExit();
        startServer(root, jar, log, Map.of());
        waitForHealth(log);
        LearnerConsole.show("Kalinka is running at " + PUBLIC_URL);
        LearnerConsole.show("Server log: " + log);
        LearnerConsole.show("Press Ctrl+C to stop.");
        showPage.accept(PUBLIC_URL);
        return awaitServerEnd(log);
    }

    /**
     * Builds if needed, then runs the server jar's diagnose command on this console and returns its exit code. When
     * the build fails there is no command to run: two lines say where the build output is, and nothing is written.
     */
    static int diagnose(Path root, List<String> arguments) throws Exception {
        Path jar;
        try {
            jar = buildIfNeeded(root);
        } catch (StepFailure failedBuild) {
            LearnerConsole.warn("Kalinka could not build the server, so it made no bundle. The build output is in "
                    + withTilde(root.resolve("target").resolve("academy-build.log")) + ".");
            LearnerConsole.warn(FAILED_BUILD_GUIDE);
            return EXIT_FAILED;
        }
        List<String> command = new ArrayList<>(List.of(javaExecutable(), "-D" + REPOSITORY_PROPERTY + "=" + root,
                "-jar", jar.toString(), DIAGNOSE));
        command.addAll(arguments);
        return new ProcessBuilder(command).directory(root.toFile()).inheritIO().start().waitFor();
    }

    /** The path with the user's home shown as "~"; both are compared as real paths, so a short name counts too. */
    static String withTilde(Path path) {
        Path shown = path.toAbsolutePath().normalize();
        Path home = Path.of(System.getProperty("user.home")).toAbsolutePath().normalize();
        try {
            shown = realPath(shown);
            home = realPath(home);
        } catch (IOException unresolvable) {
            // The paths as given are compared instead.
        }
        return shown.startsWith(home) ? "~" + File.separator + home.relativize(shown) : shown.toString();
    }

    static int awaitServerEnd(Path log) throws InterruptedException {
        int exit = server.waitFor();
        if (!stopping) {
            LearnerConsole.warn("Kalinka: the server stopped (exit code " + exit + "); see " + log);
            return EXIT_FAILED;
        }
        return EXIT_OK;
    }

    record Step(String name, boolean passed, String detail) {
    }

    /** One self-test step before the last: its name and the check that gives its detail or throws. */
    record Check(String name, Callable<String> action) {
    }

    static int selfTest(Path root) {
        Path log = serverLog(root);
        SelfTestRun run = new SelfTestRun(root, log);
        List<Check> checks = List.of(
                new Check("1 home", run::chooseHome),
                new Check("2 record git status", run::recordGitStatus),
                new Check("3 build and start the server", run::startTheServer),
                new Check("4 zero progress before the run", run::checkZeroProgress),
                new Check("5 run " + SELF_TEST_ITEM, run::runTheLessonTest),
                new Check("6 one event recorded", run::checkOneEvent),
                new Check("7 git status unchanged", run::checkGitStatusUnchanged));
        stopServerOnExit();
        List<Step> steps = new ArrayList<>();
        try {
            for (Check check : checks) {
                steps.add(new Step(check.name(), true, check.action().call()));
            }
        } catch (StepFailure failure) {
            steps.add(new Step(checks.get(steps.size()).name(), false, failure.getMessage()));
        } catch (Throwable unexpected) { // the launcher boundary: an unexpected problem fails this step, never more
            steps.add(new Step(checks.get(steps.size()).name(), false, describe(unexpected)));
        } finally {
            boolean stopped = stopServer();
            for (int index = steps.size(); index < checks.size(); index++) {
                steps.add(new Step(checks.get(index).name(), false, "not run: an earlier step failed"));
            }
            steps.add(new Step("8 stop the server", stopped, stopped ? "stopped" : "the server did not stop"));
        }
        return report(steps, log);
    }

    static int report(List<Step> steps, Path log) {
        boolean allPassed = true;
        for (Step step : steps) {
            if (step.passed()) {
                LearnerConsole.show("PASS " + step.name() + ": " + step.detail());
            } else {
                LearnerConsole.warn("FAIL " + step.name() + ": " + step.detail());
            }
            allPassed &= step.passed();
        }
        if (allPassed) {
            LearnerConsole.show("Self-test passed.");
            return EXIT_OK;
        }
        LearnerConsole.warn("Self-test failed. Server log: " + log);
        return EXIT_FAILED;
    }

    // The state one self-test carries from step to step; each check returns the detail its PASS line shows.
    private static final class SelfTestRun {

        private final Path root;
        private final Path log;
        private Path home;
        private String statusBefore;

        SelfTestRun(Path root, Path log) {
            this.root = root;
            this.log = log;
        }

        String chooseHome() throws IOException {
            home = selfTestHome();
            return home.toString();
        }

        String recordGitStatus() throws Exception {
            statusBefore = gitStatus(root);
            return statusBefore.isEmpty() ? "clean" : "recorded";
        }

        String startTheServer() throws Exception {
            if (portAnswers()) {
                throw new StepFailure("port " + PORT + " is in use: stop the other program first");
            }
            Path jar = buildIfNeeded(root);
            startServer(root, jar, log, Map.of("ACADEMY_HOME", home.toString()));
            waitForHealth(log);
            return "health 200";
        }

        String checkZeroProgress() throws Exception {
            String before = progress();
            String withoutDevProfile = before.replaceFirst(",\"devProfile\":\"(?:[^\"\\\\]|\\\\.)*\"", "");
            if (!withoutDevProfile.startsWith(ZERO_PROGRESS_START) || !before.contains("\"devProfile\":\"")) {
                throw new StepFailure("expected an answer that starts with " + ZERO_PROGRESS_START
                        + " and shows devProfile, got " + before);
            }
            return "no events, devProfile shown";
        }

        String runTheLessonTest() throws Exception {
            Path mavenLog = root.resolve("target").resolve("academy-self-test-maven.log");
            int mavenExit = maven(root, mavenLog, Map.of("ACADEMY_HOME", home.toString()),
                    "-B", "-q", "-pl", "courses/api-rest-assured", "-am", "test", "-Dacademy.course.tests.skip=false",
                    "-Dtest=" + SELF_TEST_TEST, "-Dsurefire.failIfNoSpecifiedTests=false");
            if (mavenExit != 0) {
                throw new StepFailure("the lesson test run failed (Maven exit " + mavenExit + "); see " + mavenLog);
            }
            return "Maven exit 0";
        }

        String checkOneEvent() throws Exception {
            String after = awaitOneEvent();
            long lines = eventLines(home);
            if (lines != 1) {
                throw new StepFailure("expected exactly one line in " + home.resolve("events.jsonl") + ", found "
                        + lines + "; progress " + after);
            }
            return SELF_TEST_ITEM + " PASSED, one line in events.jsonl";
        }

        String checkGitStatusUnchanged() throws Exception {
            String statusAfter = gitStatus(root);
            if (!statusAfter.equals(statusBefore)) {
                throw new StepFailure("git status --porcelain changed: before [" + statusBefore + "], after ["
                        + statusAfter + "]");
            }
            return "unchanged";
        }
    }

    /**
     * ACADEMY_HOME when set, otherwise a new temporary folder; never the default profile and never the
     * user home itself. Both are compared as real paths, so a junction, a symbolic link or a Windows 8.3
     * short name to either one is refused too.
     */
    static Path selfTestHome() throws IOException {
        String fromEnv = System.getenv("ACADEMY_HOME");
        Path home;
        if (fromEnv != null && !fromEnv.isBlank()) {
            home = Path.of(fromEnv.strip()).toAbsolutePath().normalize();
        } else {
            home = Files.createTempDirectory("kalinka-self-test-").toAbsolutePath().normalize();
        }
        Path userHome = Path.of(System.getProperty("user.home"));
        Path defaultProfile = userHome.resolve(".kalinka").resolve("profiles").resolve("default");
        Path realHome = realPath(home);
        if (realHome.equals(realPath(defaultProfile))) {
            throw new StepFailure("ACADEMY_HOME " + home + " is the default profile " + defaultProfile
                    + "; the self-test never uses it. Unset ACADEMY_HOME or point it to an empty folder.");
        }
        if (realHome.equals(realPath(userHome))) {
            throw new StepFailure("ACADEMY_HOME " + home + " is the user home " + userHome
                    + "; the self-test never uses it. Unset ACADEMY_HOME or point it to an empty folder.");
        }
        Files.createDirectories(home);
        return home;
    }

    /**
     * The real path of {@code path}, even when it does not exist yet. The longest existing prefix goes through
     * {@link Path#toRealPath}, which follows links and expands short names, and the rest is appended unchanged.
     */
    static Path realPath(Path path) throws IOException {
        Path absolute = path.toAbsolutePath().normalize();
        Path existing = absolute;
        while (existing != null && !Files.exists(existing)) {
            existing = existing.getParent();
        }
        if (existing == null) {
            return absolute;
        }
        return existing.toRealPath().resolve(existing.relativize(absolute));
    }

    static String gitStatus(Path root) throws Exception {
        String pathVariable = Optional.ofNullable(System.getenv("PATH")).orElse("");
        Path executable = findOnPath("git", pathVariable, windows())
                .orElseThrow(() -> new StepFailure("find git: install Git and make sure it is on PATH"));
        Process git = new ProcessBuilder(executable.toString(), "status", "--porcelain").directory(root.toFile())
                .redirectErrorStream(true).start();
        String out = new String(git.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        if (git.waitFor() != 0) {
            throw new StepFailure("git status --porcelain failed: " + out);
        }
        return out;
    }

    /**
     * The absolute path of the first executable called {@code name} ({@code name.exe} on Windows) in
     * the folders of {@code pathVariable}, or empty. The caller runs that absolute path, so the program
     * that runs is the file checked here; a relative PATH entry resolves against the working directory.
     */
    static Optional<Path> findOnPath(String name, String pathVariable, boolean windows) {
        if (pathVariable.isBlank()) {
            return Optional.empty();
        }
        String fileName = windows ? name + ".exe" : name;
        for (String folder : pathVariable.split(File.pathSeparator)) {
            if (folder.isBlank()) {
                continue;
            }
            try {
                Path candidate = Path.of(folder.strip()).resolve(fileName);
                if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                    return Optional.of(candidate.toAbsolutePath().normalize());
                }
            } catch (InvalidPathException malformed) { // a malformed PATH entry is skipped, as the shell does
            }
        }
        return Optional.empty();
    }

    static String awaitOneEvent() throws Exception {
        long deadline = System.nanoTime() + EVENT_LIMIT.toNanos();
        String last = "";
        while (System.nanoTime() < deadline) {
            last = progress();
            if (count(last, "\"item\":\"") == 1 && last.contains("\"item\":\"" + SELF_TEST_ITEM + "\"")
                    && last.contains("\"lastStatus\":\"PASSED\"") && last.contains("\"counts\":{\"events\":1,")) {
                return last;
            }
            Thread.sleep(100);
        }
        throw new StepFailure("within " + EVENT_LIMIT.toSeconds() + " s, progress did not show exactly one item "
                + SELF_TEST_ITEM + " PASSED with counts.events 1; last answer " + last);
    }

    static int count(String text, String part) {
        int found = 0;
        for (int position = text.indexOf(part); position >= 0;
                position = text.indexOf(part, position + part.length())) {
            found++;
        }
        return found;
    }

    static long eventLines(Path home) throws IOException {
        Path file = home.resolve("events.jsonl");
        if (!Files.exists(file)) {
            return 0;
        }
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            return lines.filter(line -> !line.isBlank()).count();
        }
    }

    static Path serverLog(Path root) {
        return root.resolve("target").resolve("academy-server.log");
    }

    static void stopServerOnExit() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            stopping = true;
            stopServer();
        }, "kalinka-stop"));
    }

    static boolean portAnswers() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", PORT), 500);
            return true;
        } catch (IOException refused) {
            return false;
        }
    }

    /** Builds the server jar when it is missing or older than any pom.xml or src/main file of a module. */
    static Path buildIfNeeded(Path root) throws Exception {
        Optional<Path> built = serverJar(root);
        if (built.isPresent() && !newerSourceExists(root, Files.getLastModifiedTime(built.get()))) {
            return built.get();
        }
        LearnerConsole.show("Building Kalinka (the first start can take a few minutes)...");
        Path buildLog = root.resolve("target").resolve("academy-build.log");
        int exit = maven(root, buildLog, Map.of(),
                "-B", "-q", "-DskipTests", "-pl", "academy-server", "-am", "package");
        if (exit != 0) {
            throw new StepFailure("could not build the server (Maven exit " + exit + "); see " + buildLog);
        }
        return serverJar(root)
                .orElseThrow(() -> new StepFailure("the build finished but academy-server/target has no server jar"));
    }

    static Optional<Path> serverJar(Path root) throws IOException {
        Path target = root.resolve("academy-server").resolve("target");
        if (!Files.isDirectory(target)) {
            return Optional.empty();
        }
        try (Stream<Path> files = Files.list(target)) {
            return files.filter(file -> file.getFileName().toString().matches("academy-server-.*\\.jar"))
                    .max((first, second) -> lastModified(first).compareTo(lastModified(second)));
        }
    }

    static boolean newerSourceExists(Path root, FileTime jarTime) throws IOException {
        if (isNewer(root.resolve("pom.xml"), jarTime)) {
            return true;
        }
        for (String module : modules(root)) {
            Path dir = root.resolve(module);
            if (isNewer(dir.resolve("pom.xml"), jarTime)) {
                return true;
            }
            Path main = dir.resolve("src").resolve("main");
            if (Files.isDirectory(main)) {
                try (Stream<Path> files = Files.walk(main)) {
                    if (files.filter(Files::isRegularFile).anyMatch(file -> isNewer(file, jarTime))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static List<String> modules(Path root) throws IOException {
        Matcher module = Pattern.compile("<module>\\s*([^<\\s]+)\\s*</module>")
                .matcher(Files.readString(root.resolve("pom.xml"), StandardCharsets.UTF_8));
        List<String> modules = new ArrayList<>();
        while (module.find()) {
            modules.add(module.group(1));
        }
        return modules;
    }

    static boolean isNewer(Path file, FileTime than) {
        return Files.exists(file) && lastModified(file).compareTo(than) > 0;
    }

    static FileTime lastModified(Path file) {
        try {
            return Files.getLastModifiedTime(file);
        } catch (IOException unreadable) {
            return FileTime.fromMillis(0);
        }
    }

    /** Runs the Maven wrapper with output to {@code log}; the JDK running this launcher is Maven's JDK. */
    static int maven(Path root, Path log, Map<String, String> env, String... args) throws Exception {
        List<String> command = new ArrayList<>();
        if (windows()) {
            command.add("cmd.exe");
            command.add("/c");
            command.add(root.resolve("mvnw.cmd").toString());
        } else {
            command.add(root.resolve("mvnw").toString());
        }
        command.addAll(List.of(args));
        Files.createDirectories(log.getParent());
        ProcessBuilder builder = new ProcessBuilder(command).directory(root.toFile()).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.to(log.toFile()));
        builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
        builder.environment().putAll(env);
        return builder.start().waitFor();
    }

    static void startServer(Path root, Path jar, Path log, Map<String, String> env) throws IOException {
        Files.createDirectories(log.getParent());
        ProcessBuilder builder = new ProcessBuilder(javaExecutable(), "-D" + REPOSITORY_PROPERTY + "=" + root, "-jar",
                jar.toString()).directory(root.toFile()).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.to(log.toFile()));
        builder.environment().putAll(env);
        server = builder.start();
    }

    static String javaExecutable() {
        return Path.of(System.getProperty("java.home"), "bin", windows() ? "java.exe" : "java").toString();
    }

    static void waitForHealth(Path log) throws Exception {
        long deadline = System.nanoTime() + HEALTH_LIMIT.toNanos();
        while (System.nanoTime() < deadline) {
            if (!server.isAlive()) {
                throw new StepFailure("the server stopped while starting; see " + log);
            }
            if (status("/actuator/health") == 200) {
                return;
            }
            Thread.sleep(250);
        }
        throw new StepFailure("the server did not answer /actuator/health within " + HEALTH_LIMIT.toSeconds()
                + " s; see " + log);
    }

    static int status(String path) {
        try {
            return http().send(request(path), HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (IOException unreachable) {
            return -1;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return -1;
        }
    }

    static String progress() throws Exception {
        HttpResponse<String> response = http().send(request("/api/progress"),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new StepFailure("GET /api/progress answered " + response.statusCode());
        }
        return response.body().strip();
    }

    static HttpRequest request(String path) {
        return HttpRequest.newBuilder(URI.create(BASE + path)).timeout(Duration.ofSeconds(3)).GET().build();
    }

    static synchronized HttpClient http() {
        if (client == null) {
            client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(1)).build();
        }
        return client;
    }

    /** Stops the server if one was started; true when no server process is left running. */
    static boolean stopServer() {
        Process process = server;
        if (process == null) {
            return true;
        }
        try {
            if (process.isAlive()) {
                process.destroy();
                if (!process.waitFor(15, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    process.waitFor(5, TimeUnit.SECONDS);
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
        return !process.isAlive();
    }

    /** No browser in CI, or on Linux without a display. */
    static boolean headless() {
        String ci = System.getenv("CI");
        if (ci != null && !ci.isBlank() && !ci.equalsIgnoreCase("false")) {
            return true;
        }
        return !windows() && !mac() && System.getenv("DISPLAY") == null && System.getenv("WAYLAND_DISPLAY") == null;
    }

    static void showUrl(String url) {
        LearnerConsole.show("Open " + url + " in your browser.");
    }

    static void openBrowser(String url) {
        List<String> command = windows() ? List.of("rundll32", "url.dll,FileProtocolHandler", url)
                : mac() ? List.of("open", url) : List.of("xdg-open", url);
        try {
            new ProcessBuilder(command).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException noBrowser) {
            showUrl(url);
        }
    }

    static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    static boolean mac() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("mac");
    }

    /** One line for the console: the message only, never a class name or a stack trace. */
    static String describe(Throwable problem) {
        String message = problem.getMessage();
        String text = message == null || message.isBlank() ? "no details available" : message;
        return text.replaceAll("\\s+", " ").strip();
    }
}

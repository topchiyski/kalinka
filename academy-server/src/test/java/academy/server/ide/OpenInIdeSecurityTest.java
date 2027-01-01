package academy.server.ide;

import academy.server.Await;
import academy.server.Learner;
import academy.server.RawHttp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.http.HttpResponse;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

/**
 * Opening a course file in the IDE answers only Kalinka's own page, opens only files inside the course and starts
 * the IDE safely. Every refused request starts nothing: the launcher here only records its calls.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(IdeTestConfig.class)
class OpenInIdeSecurityTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String OPEN = "/api/ide/open";
    private static final String JSON_TYPE = "Content-Type: application/json";

    @TempDir
    static Path home;

    @TempDir
    static Path computer;

    @DynamicPropertySource
    static void testComputer(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
        registry.add("academy.repository", () -> CourseTree.in(computer).toString());
    }

    @LocalServerPort
    int port;

    @Value("${server.address}")
    String serverAddress;

    @Autowired
    RecordingLauncher launcher;

    @Autowired
    FakeIdeLauncher fakeIde;

    @Autowired
    IdeSettings settings;

    RawHttp http;

    @BeforeEach
    void freshLauncher() {
        fakeIde.reset();
        http = new RawHttp(port);
    }

    @Test
    void aPostWithNoOriginIsRefused() throws IOException {
        assertRefusedByTheGuard(localHost(), pageClient(), JSON_TYPE);
    }

    @Test
    void aPostFromAnotherSiteIsRefused() throws IOException {
        assertRefusedByTheGuard(localHost(), "Origin: http://evil.example", pageClient(), JSON_TYPE);
    }

    @Test
    void aPostFromAnotherLocalPortIsRefused() throws IOException {
        int otherPort = port == 65535 ? 1 : port + 1;

        assertRefusedByTheGuard(localHost(), "Origin: http://localhost:" + otherPort, pageClient(), JSON_TYPE);
    }

    @Test
    void aPostWithTwoOriginsIsRefused() throws IOException {
        assertRefusedByTheGuard(localHost(), pageOrigin(), pageOrigin(), pageClient(), JSON_TYPE);
    }

    @Test
    void aPostWithoutTheClientHeaderIsRefused() throws IOException {
        assertRefusedByTheGuard(localHost(), pageOrigin(), JSON_TYPE);
    }

    @Test
    void aPostWithAForeignHostIsRefused() throws IOException {
        assertRefusedByTheGuard("Host: evil.example:" + port, pageOrigin(), pageClient(), JSON_TYPE);
    }

    @Test
    void theOpenEndpointIsServedOnLoopbackOnly() throws IOException {
        RawHttp.Response control = http.sendExact("POST", OPEN, open(CourseTree.TEST_FILE, 3).toString(), localHost(),
                pageOrigin(), pageClient(), JSON_TYPE);

        assertThat(InetAddress.getByName(serverAddress).isLoopbackAddress())
                .as("server.address %s is a loopback address", serverAddress).isTrue();
        assertThat(control.status()).as("control: the page's request over loopback").isEqualTo(200);
    }

    @Test
    void nonLoopbackAddressesRefuseTheOpenEndpoint() throws IOException {
        List<String> checked = new ArrayList<>();
        List<String> unusable = new ArrayList<>();

        try (ServerSocket wildcard = new ServerSocket(0)) {
            for (InetAddress address : nonLoopbackAddresses()) {
                // An address where a listener on every address is not reachable proves nothing about the server.
                if (!connects(address, wildcard.getLocalPort())) {
                    unusable.add(address.getHostAddress());
                    continue;
                }
                assertThat(connects(address, port)).as("the server's port on %s", address.getHostAddress()).isFalse();
                checked.add(address.getHostAddress());
            }
        }

        // A machine with no usable address passes and says so: the one skip a security case may use is the link case.
        System.out.println(checked.isEmpty()
                ? "OpenInIdeSecurityTest: found no non-loopback address to check; not usable: " + unusable
                : "OpenInIdeSecurityTest: the open endpoint is not reachable on " + checked + "; not usable: "
                        + unusable);
    }

    @Test
    void intellijReceivesTheLineAndTheAbsolutePath() throws IOException {
        Path file = courseFolder().resolve(CourseTree.CYRILLIC_FILE).toRealPath();
        Path intellij = computer.resolve(CourseTree.INTELLIJ_PROGRAM).toRealPath();

        JsonNode answer = answerTo(open(CourseTree.CYRILLIC_FILE, 2));

        assertThat(answer.path("result").stringValue()).as("result").isEqualTo("opened");
        assertThat(fakeIde.seen()).singleElement().satisfies(seen -> {
            assertThat(seen.program()).as("the IDE program chosen").isEqualTo(intellij.toString());
            assertThat(seen.arguments()).as("the arguments IntelliJ IDEA receives, read from the %s", seen.source())
                    .containsExactly("--line", "2", file.toString());
        });
    }

    @Test
    void visualStudioCodeReceivesGotoWithPathAndLine() throws IOException {
        Path file = courseFolder().resolve(CourseTree.CYRILLIC_FILE).toRealPath();
        Path visualStudioCode = computer.resolve(CourseTree.VISUAL_STUDIO_CODE_PROGRAM).toRealPath();

        JsonNode answer = answerTo(open(CourseTree.CYRILLIC_FILE, 4).put("ide", "vscode"));

        assertThat(answer.path("ide").stringValue()).as("ide").isEqualTo("vscode");
        assertThat(fakeIde.seen()).singleElement().satisfies(seen -> {
            assertThat(seen.program()).as("the IDE program chosen").isEqualTo(visualStudioCode.toString());
            assertThat(seen.arguments())
                    .as("the arguments Visual Studio Code receives, read from the %s", seen.source())
                    .containsExactly("--goto", file + ":4");
        });
    }

    @Test
    void aDashFileReachesTheFakeIdeAsAnAbsolutePath() throws IOException {
        Path dash = courseFolder().resolve("-dash.java").toRealPath();

        answerTo(open("-dash.java", 1));

        assertThat(fakeIde.seen()).singleElement().satisfies(seen -> assertThat(seen.arguments())
                .as("the arguments received, read from the %s", seen.source())
                .containsExactly("--line", "1", dash.toString()));
    }

    @Test
    void theFakeIdeSplitsACommandLineAsWindowsDoes() {
        String commandLine = "C:\\jdk\\bin\\java.exe --line 2 \"C:\\Мои тесты\\Урок.java\" a\\\\\"b c\" d\\\"e f\\g \"\"";

        assertThat(FakeIde.windowsWords(commandLine)).containsExactly("C:\\jdk\\bin\\java.exe", "--line", "2",
                "C:\\Мои тесты\\Урок.java", "a\\b c", "d\"e", "f\\g", "");
    }

    @Test
    void theFakeIdeSeesNoElectronRunAsNodeOrNodeOptions() {
        answerTo(open(CourseTree.TEST_FILE, 3));

        assertThat(fakeIde.seen()).singleElement().satisfies(seen -> {
            assertThat(seen.electronRunAsNode()).as("ELECTRON_RUN_AS_NODE in the IDE's environment").isEmpty();
            assertThat(seen.nodeOptions()).as("NODE_OPTIONS in the IDE's environment").isEmpty();
        });
    }

    @Test
    void theFakeIdeGetsAClosedStandardInput() {
        answerTo(open(CourseTree.TEST_FILE, 3));

        assertThat(fakeIde.seen()).singleElement().satisfies(seen ->
                assertThat(seen.inputEnded()).as("the IDE's standard input ends at once").isTrue());
    }

    @Test
    void aFakeIdeThatFloodsItsOutputStillAnswersOpened() {
        JsonNode answer = answerTo(open(CourseTree.TEST_FILE, 3));

        assertThat(answer.path("result").stringValue()).as("result after a megabyte of output each way")
                .isEqualTo("opened");
    }

    @Test
    void theFakeIdeWorksInTheCourseFolder() throws IOException {
        Path course = courseFolder().toRealPath();

        answerTo(open(CourseTree.TEST_FILE, 3));

        List<FakeIdeRecord> seen = fakeIde.seen();
        assertThat(seen).as("fake IDE launches").hasSize(1);
        assertThat(seen.getFirst().folder().toRealPath()).as("the IDE's working folder").isEqualTo(course);
    }

    @Test
    void noAnswerHoldsAnAbsolutePathOrTheHomePath() throws IOException {
        List<String> answers = answersToEveryKindOfRequest();

        for (String answer : answers) {
            for (String path : pathsThatMustNotShow()) {
                assertThat(answer).as("an answer").doesNotContain(path, path.replace("\\", "\\\\"));
            }
        }
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void noLogLineHoldsAnAbsolutePathOrTheHomePath(CapturedOutput output) throws IOException {
        answersToEveryKindOfRequest();

        assertThat(output.getAll()).as("the log").contains("open in IDE: result opened");
        for (String path : pathsThatMustNotShow()) {
            assertThat(output.getAll()).as("the log").doesNotContain(path);
        }
    }

    @Test
    void aGetOnAnIdePathLaunchesNothing() throws IOException {
        Map<String, Integer> expected = Map.of(OPEN, 405, "/api/ide/found", 200, "/api/ide/other", 404);

        for (Map.Entry<String, Integer> path : expected.entrySet()) {
            RawHttp.Response response = http.send("GET", path.getKey() + "?course=demo&file=notes.md&line=1",
                    pageOrigin(), pageClient());

            assertThat(response.status()).as("GET %s", path.getKey()).isEqualTo(path.getValue());
        }
        assertThat(launcher.calls()).as("launches after GET requests").isEmpty();
    }

    @Test
    void aHeadOnAnIdePathLaunchesNothing() throws IOException {
        Map<String, Integer> expected = Map.of(OPEN, 405, "/api/ide/found", 200, "/api/ide/other", 404);

        for (Map.Entry<String, Integer> path : expected.entrySet()) {
            RawHttp.Response response = http.send("HEAD", path.getKey(), pageOrigin(), pageClient());

            assertThat(response.status()).as("HEAD %s", path.getKey()).isEqualTo(path.getValue());
        }
        assertThat(launcher.calls()).as("launches after HEAD requests").isEmpty();
    }

    @Test
    void aPutOnAnIdePathLaunchesNothing() throws IOException {
        Map<String, Integer> expected = Map.of(OPEN, 405, "/api/ide/found", 405, "/api/ide/other", 404);

        for (Map.Entry<String, Integer> path : expected.entrySet()) {
            RawHttp.Response response = http.sendExact("PUT", path.getKey(), open(CourseTree.TEST_FILE, 3).toString(),
                    "Host: localhost:" + port, pageOrigin(), pageClient(), "Content-Type: application/json");

            assertThat(response.status()).as("PUT %s", path.getKey()).isEqualTo(path.getValue());
        }
        assertThat(launcher.calls()).as("launches after PUT requests").isEmpty();
    }

    @Test
    void anAbsolutePathIsRefused() {
        Path inside = CourseTree.courseFolder(testClone()).resolve("notes.md").toAbsolutePath();

        assertRefused(open(inside.toString(), 1), "outside-course");
        assertRefused(open("/etc/passwd", 1), "outside-course");
    }

    @Test
    void aParentSegmentInFrontIsRefused() {
        assertRefused(open("../secret.java", 1), "outside-course");
    }

    @Test
    void aParentSegmentInTheMiddleIsRefused() {
        assertRefused(open("src/../../secret.java", 1), "outside-course");
    }

    @Test
    void anEncodedParentSegmentIsRefused() {
        assertRefused(open("%2e%2e/secret.java", 1), "outside-course");
        assertRefused(open("%2E%2E%2Fsecret.java", 1), "outside-course");
    }

    @Test
    void aBackslashTraversalIsRefused() {
        assertRefused(open("src\\..\\..\\secret.java", 1), "outside-course");
    }

    @Test
    void aWindowsNetworkPathIsRefused() {
        assertRefused(open("\\\\server\\share\\secret.java", 1), "outside-course");
        assertRefused(open("//server/share/secret.java", 1), "outside-course");
    }

    @Test
    void aDriveLetterIsRefused() {
        assertRefused(open("C:/Windows/win.ini", 1), "outside-course");
        assertRefused(open("C:secret.java", 1), "outside-course");
    }

    @Test
    void aColonIsRefused() {
        // On Windows "notes.md:hidden" names an alternate data stream of notes.md.
        assertRefused(open("notes.md:hidden", 1), "outside-course");
    }

    @Test
    void aNulCharacterIsRefused() {
        assertRefused(open("notes.md\u0000.java", 1), "outside-course");
    }

    @Test
    void otherControlCharactersAreRefused() {
        for (String file : List.of("notes\n.md", "notes\r.md", "notes\t.md", "notes\u007f.md", "notes\u001b.md")) {
            assertRefused(open(file, 1), "outside-course");
        }
    }

    @Test
    void aSegmentEndingInADotIsRefused() {
        assertRefused(open("notes.md.", 1), "outside-course");
        assertRefused(open("src./test/java/demo/FirstTest.java", 1), "outside-course");
    }

    @Test
    void aSegmentEndingInASpaceIsRefused() {
        assertRefused(open("notes.md ", 1), "outside-course");
        assertRefused(open("src /test/java/demo/FirstTest.java", 1), "outside-course");
    }

    @Test
    void windowsDeviceNamesAreRefused() {
        for (String file : List.of("CON", "NUL", "COM1", "CON.java", "nul.md", "COM1.java", "prn.md", "Aux.java",
                "LPT9.md", "com9.md", "src/con.java")) {
            assertRefused(open(file, 1), "outside-course");
        }
    }

    @Test
    void aPathIntoGitIsRefused() {
        assertRefused(open(".git/notes.md", 1), "outside-course");
    }

    @Test
    void aPathIntoTargetIsRefused() {
        assertRefused(open("target/Built.java", 1), "not-allowed-type");
    }

    @Test
    void aFolderIsRefused() {
        assertRefused(open("src/test", 1), "not-allowed-type");
    }

    @Test
    void aMissingFileIsRefused() {
        assertRefused(open("src/test/java/demo/Missing.java", 1), "no-such-file");
    }

    @Test
    void otherFileTypesAreRefused() {
        for (String file : List.of("Program.class", "tool.exe", "run.bat", "README")) {
            assertRefused(open(file, 1), "not-allowed-type");
        }
    }

    @Test
    void anUnknownCourseIsRefused() {
        ObjectNode request = open("notes.md", 1).put("course", "nope");

        assertRefused(request, "not-a-course");
    }

    @Test
    void aLinkThatPointsOutsideTheCourseIsRefused() throws IOException {
        Path link = CourseTree.courseFolder(testClone()).resolve("leak.java");
        boolean linked = makeLink(link, testClone().resolve("secret.java"));
        assumeThat(linked).as("this machine can create a symbolic link (the case must run in CI)").isTrue();

        assertRefused(open("leak.java", 1), "outside-course");
    }

    @Test
    void aLineOfZeroIsRefused() {
        assertRefused(open(CourseTree.TEST_FILE, 0), "line-out-of-range");
    }

    @Test
    void aNegativeLineIsRefused() {
        assertRefused(open(CourseTree.TEST_FILE, -1), "line-out-of-range");
    }

    @Test
    void aLineBeyondTheFileIsRefused() {
        assertRefused(open(CourseTree.TEST_FILE, CourseTree.TEST_LINES + 1), "line-out-of-range");
    }

    @Test
    void aLineThatIsNotANumberIsRefused() {
        ObjectNode words = open(CourseTree.TEST_FILE, 1).put("line", "twelve");
        ObjectNode fraction = open(CourseTree.TEST_FILE, 1).put("line", 1.5);

        assertRefused(words, "line-out-of-range");
        assertRefused(fraction, "line-out-of-range");
    }

    @Test
    void aFileNamedWithALeadingDashArrivesAsAnAbsolutePath() throws IOException {
        Path dash = CourseTree.courseFolder(testClone()).resolve("-dash.java").toRealPath();

        JsonNode answer = answerTo(open("-dash.java", 2));

        assertThat(answer.path("result").stringValue()).as("result").isEqualTo("opened");
        assertThat(launcher.calls()).singleElement().satisfies(call -> {
            assertThat(call.arguments()).as("IntelliJ IDEA's arguments").containsExactly("--line", "2",
                    dash.toString());
            assertThat(call.arguments().getLast()).as("the file argument").doesNotStartWith("-");
        });
    }

    @Test
    void twoRequestsAtOnceGiveOneLaunchAndOneBusy() {
        launcher.holdLaunches();
        CompletableFuture<JsonNode> first =
                CompletableFuture.supplyAsync(() -> answerTo(open(CourseTree.TEST_FILE, 3)));
        Await.until(Duration.ofSeconds(10), () -> launcher.calls().size() == 1,
                "the first request to reach the launcher");

        JsonNode second = answerTo(open(CourseTree.TEST_FILE, 4));
        launcher.letGo();

        assertThat(second.path("result").stringValue()).as("second result").isEqualTo("failed");
        assertThat(second.path("reason").stringValue()).as("second reason").isEqualTo("busy");
        assertThat(first.join().path("result").stringValue()).as("first result").isEqualTo("opened");
        assertThat(launcher.calls()).as("launches").hasSize(1);
    }

    @Test
    void aBodyThatIsNoRequestIsRefused() {
        for (String body : List.of("null", "[]", "\"notes.md\"", "{}", "{\"course\":7,\"file\":[],\"line\":\"1\"}")) {
            HttpResponse<String> response = Learner.post(port, OPEN, body);

            assertThat(launcher.calls()).as("launches for %s", body).isEmpty();
            assertThat(response.statusCode()).as("status for %s", body).isEqualTo(200);
            assertThat(JSON.readTree(response.body()).path("reason").stringValue()).as("reason for %s", body)
                    .isEqualTo("not-a-course");
        }
    }

    @Test
    void aPostCannotTurnOnUnclickedPrograms() throws IOException {
        String body = open(CourseTree.TEST_FILE, 3).put("tryUnclickedPrograms", true)
                .put("academy.ide.try-unclicked-programs", true).toString();

        RawHttp.Response answer = http.sendExact("POST", OPEN, body, localHost(), pageOrigin(), pageClient(),
                JSON_TYPE, "academy.ide.try-unclicked-programs: true", "X-Academy-Try-Unclicked-Programs: true");
        RawHttp.Response found = http.send("GET", "/api/ide/found");

        assertThat(settings.tryUnclickedPrograms()).as("the switch after a POST that tries to turn it on").isFalse();
        assertThat(answer.status()).as("status").isEqualTo(200);
        assertThat(answer.bodyText()).as("the answer").doesNotContainIgnoringCase("unclicked");
        assertThat(found.bodyText()).as("the found list").doesNotContainIgnoringCase("unclicked");
        assertThat(launcher.calls()).as("launches: the one the POST asks for, no other").hasSize(1);
    }

    @Test
    void anOpenedFileIsAnsweredWithItsNameAndLineOnly() {
        JsonNode answer = answerTo(open(CourseTree.TEST_FILE, 3));

        assertThat(answer).isEqualTo(JSON.readTree(
                "{\"result\":\"opened\",\"ide\":\"intellij\",\"fileName\":\"FirstTest.java\",\"line\":3}"));
    }

    @Test
    void theFoundListNamesEachIdeWithoutItsProgramPath() throws IOException {
        RawHttp.Response response = http.send("GET", "/api/ide/found");

        JsonNode found = JSON.readTree(response.bodyText());
        assertThat(response.status()).as("status").isEqualTo(200);
        assertThat(found).as("the found list").hasSize(2);
        assertThat(found.get(0).path("id").stringValue()).as("the first IDE's short ID").matches("[0-9a-f]{8}");
        assertThat(found.get(0).path("ide").stringValue()).as("the first IDE").isEqualTo("intellij");
        assertThat(found.get(0).path("name").stringValue()).as("the first IDE's name").isEqualTo("IntelliJ IDEA");
        assertThat(found.get(0).path("running").booleanValue()).as("the first IDE is running").isTrue();
        assertThat(found.get(1).path("ide").stringValue()).as("the second IDE").isEqualTo("vscode");
        assertThat(found.get(1).path("name").stringValue()).as("the second IDE's name")
                .isEqualTo("Visual Studio Code");
        assertThat(found.get(1).path("running").booleanValue()).as("the second IDE is running").isFalse();
        assertThat(response.bodyText()).as("the found list").doesNotContain("idea64", "Code.exe", "programs");
        assertThat(launcher.calls()).as("launcher calls").isEmpty();
    }

    private void assertRefusedByTheGuard(String... headers) throws IOException {
        String body = open(CourseTree.TEST_FILE, 3).toString();

        RawHttp.Response refused = http.sendExact("POST", OPEN, body, headers);

        assertThat(refused.status()).as("status for %s", List.of(headers)).isEqualTo(403);
        assertThat(refused.body()).as("body for %s", List.of(headers)).isEmpty();
        assertThat(launcher.calls()).as("launches for %s", List.of(headers)).isEmpty();
        RawHttp.Response control = http.sendExact("POST", OPEN, body, localHost(), pageOrigin(), pageClient(),
                JSON_TYPE);
        assertThat(control.status()).as("control: the same request from the page").isEqualTo(200);
    }

    private List<String> answersToEveryKindOfRequest() throws IOException {
        Path inside = courseFolder().resolve("notes.md").toAbsolutePath();
        List<ObjectNode> requests = List.of(open(CourseTree.TEST_FILE, 3), open(CourseTree.CYRILLIC_FILE, 2),
                open(CourseTree.CYRILLIC_FILE, 2).put("ide", "vscode"), open(inside.toString(), 1),
                open(home.resolve("notes.md").toString(), 1), open("../secret.java", 1), open("missing.md", 1),
                open("notes.md", 99), open("notes.md", 1).put("course", inside.toString()));
        List<String> answers = new ArrayList<>();
        for (ObjectNode request : requests) {
            answers.add(Learner.post(port, OPEN, request.toString()).body());
        }
        answers.add(http.send("GET", "/api/ide/found").bodyText());
        return answers;
    }

    private static List<String> pathsThatMustNotShow() throws IOException {
        return List.of(computer.toString(), computer.toRealPath().toString(), home.toString(),
                home.toRealPath().toString(), System.getProperty("user.home"));
    }

    private static Path courseFolder() {
        return CourseTree.courseFolder(testClone());
    }

    private static List<InetAddress> nonLoopbackAddresses() throws SocketException {
        List<InetAddress> addresses = new ArrayList<>();
        for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (network.isUp() && !network.isLoopback()) {
                Collections.list(network.getInetAddresses()).stream()
                        .filter(address -> !address.isLoopbackAddress()).forEach(addresses::add);
            }
        }
        return addresses;
    }

    private static boolean connects(InetAddress address, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(address, port), 1500);
            return true;
        } catch (IOException notReached) {
            return false;
        }
    }

    private String localHost() {
        return "Host: localhost:" + port;
    }

    private void assertRefused(ObjectNode request, String reason) {
        HttpResponse<String> response = Learner.post(port, OPEN, request.toString());

        assertThat(launcher.calls()).as("launches for %s", request).isEmpty();
        assertThat(response.statusCode()).as("status for %s", request).isEqualTo(200);
        JsonNode answer = JSON.readTree(response.body());
        assertThat(answer.path("result").stringValue()).as("result for %s", request).isEqualTo("failed");
        assertThat(answer.path("reason").stringValue()).as("reason for %s", request).isEqualTo(reason);
    }

    private JsonNode answerTo(ObjectNode request) {
        HttpResponse<String> response = Learner.post(port, OPEN, request.toString());
        assertThat(response.statusCode()).as("status for %s", request).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static ObjectNode open(String file, int line) {
        return JSON.createObjectNode().put("course", CourseTree.COURSE).put("file", file).put("line", line);
    }

    private static Path testClone() {
        return CourseTree.in(computer);
    }

    private static boolean makeLink(Path link, Path target) throws IOException {
        if (Files.isSymbolicLink(link)) {
            return true;
        }
        try {
            Files.createSymbolicLink(link, target);
            return true;
        } catch (UnsupportedOperationException | FileSystemException notAllowed) {
            // Windows without developer mode refuses links to a user who is not an administrator.
            System.out.println("OpenInIdeSecurityTest: no symbolic link on this machine: " + notAllowed);
            return false;
        }
    }

    private String pageOrigin() {
        return "Origin: http://localhost:" + port;
    }

    private static String pageClient() {
        return "X-Academy-Client: academy-page";
    }
}

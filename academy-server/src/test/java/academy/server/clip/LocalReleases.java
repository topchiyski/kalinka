package academy.server.clip;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;

/**
 * A server on this computer that plays GitHub, so no test goes online. As GitHub does, it answers a release address
 * with a redirect to its file host, which holds the video; a test can make it answer anything else.
 */
public final class LocalReleases implements AutoCloseable {

    /** The tag every clip of the tests names. */
    public static final String RELEASE = "clips-2027-01-04";

    private static final String RELEASES = "/releases/";
    private static final String FILES = "/files/";
    private static final String SIGNED = "?signature=of-the-file-host";

    private final HttpServer server;
    private final Map<String, Answer> answers = new ConcurrentHashMap<>();
    private final List<String> asked = new CopyOnWriteArrayList<>();
    private final List<String> headers = new CopyOnWriteArrayList<>();

    private volatile CountDownLatch gate = new CountDownLatch(0);
    private volatile long freeBytes = Long.MAX_VALUE;

    private record Answer(int status, String location, byte[] body) {
    }

    private LocalReleases(HttpServer server) {
        this.server = server;
    }

    /** Starts the server on a free port of the loopback address. */
    public static LocalReleases start() throws IOException {
        LocalReleases releases = new LocalReleases(
                HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0));
        releases.server.createContext("/", releases::answer);
        releases.server.start();
        return releases;
    }

    /** A clip whose list entry states the size and the checksum of {@code video}. */
    public static Clip clip(String step, byte[] video) {
        return new Clip("rest-assured/01-first-request/" + step, "theory", 1, 40, video.length, sha256(video), RELEASE,
                new Captions("", ""));
    }

    /** A fetcher that asks this server, and follows a redirect only to this server's file host. */
    public ClipFetcher fetcher(Path folder) {
        return new ClipFetcher(folder, address(RELEASES),
                target -> address(FILES).getHost().equals(target.getHost()) && target.getPort() == port()
                        && target.getPath().startsWith(FILES), _ -> freeBytes);
    }

    /** Lets the disk of every fetcher of this server have room for {@code bytes}; 0 is a system that cannot tell. */
    void leaveRoomFor(long bytes) {
        freeBytes = bytes;
    }

    /** Sends {@code video} for the clip's name, after one redirect. */
    public void send(String videoName, byte[] video) {
        redirect(videoName, address(FILES) + videoName + SIGNED);
        answers.put(FILES + videoName, new Answer(200, null, video));
    }

    /** Answers a release address with a redirect to {@code location}. */
    void redirect(String videoName, String location) {
        answers.put(RELEASES + RELEASE + "/" + videoName, new Answer(302, location, new byte[0]));
    }

    /** Answers the file host's address of a video with one more redirect. */
    void redirectAgain(String videoName) {
        send(videoName, new byte[0]);
        answers.put(FILES + videoName, new Answer(302, address(FILES) + "elsewhere.mp4", new byte[0]));
    }

    /** Answers a release address with a signed address of the file host that holds nothing. */
    void redirectToNothing(String videoName) {
        redirect(videoName, address(FILES) + videoName + SIGNED);
    }

    /** Sends {@code video} from the release address itself, with no redirect. */
    void sendWithoutARedirect(String videoName, byte[] video) {
        answers.put(RELEASES + RELEASE + "/" + videoName, new Answer(200, null, video));
    }

    /** Knows no video any more: every address answers 404. */
    public void forget() {
        answers.clear();
        asked.clear();
    }

    /** Answers nothing until {@link #letGo()}, so a test can look at a download that runs. */
    public void hold() {
        gate = new CountDownLatch(1);
    }

    /** Answers again, the requests that wait first. */
    public void letGo() {
        gate.countDown();
    }

    /** Every address that was asked for, with its query, in order. */
    public List<String> asked() {
        return List.copyOf(asked);
    }

    /** The header lines of every request, each request's in the order of their names. */
    List<String> headers() {
        return List.copyOf(headers);
    }

    /** The port of this server, for the address of a host that is not on the list. */
    int port() {
        return server.getAddress().getPort();
    }

    @Override
    public void close() {
        letGo();
        server.stop(0);
    }

    private URI address(String path) {
        return URI.create("http://127.0.0.1:" + port() + path);
    }

    private void answer(HttpExchange exchange) throws IOException {
        waitAtTheGate();
        asked.add(exchange.getRequestURI().toString());
        for (String name : new TreeSet<>(exchange.getRequestHeaders().keySet())) {
            headers.add(name + ": " + String.join(", ", exchange.getRequestHeaders().get(name)));
        }
        Answer answer = answers.getOrDefault(exchange.getRequestURI().getPath(),
                new Answer(404, null, "not here".getBytes(StandardCharsets.UTF_8)));
        if (answer.location() != null) {
            exchange.getResponseHeaders().add("Location", answer.location());
        }
        exchange.sendResponseHeaders(answer.status(), answer.body().length == 0 ? -1 : answer.body().length);
        try (OutputStream body = exchange.getResponseBody()) {
            body.write(answer.body());
        } catch (IOException readerLeft) {
            // The fetcher stops reading a video that is too large; that is its right, and no error of this server.
            exchange.close();
        }
    }

    private void waitAtTheGate() {
        try {
            gate.await();
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }
}

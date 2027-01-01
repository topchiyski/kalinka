package academy.junit.grading;

import academy.junit.spi.CurrentBug;
import academy.junit.spi.ServerUrl;
import io.restassured.path.json.JsonPath;
import io.restassured.path.json.exception.JsonPathException;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Kalinka server as the bug target.
 * It uses {@code GET /shelf/bugs?item=}, {@code POST /shelf/reset}, and {@link CurrentBug} for the selection,
 * over plain JDK HTTP so its own calls never carry a selector; any answer it does not expect is {@link ShelfTrouble},
 * never an empty list or a silent pass.
 */
final class HttpTarget implements BugTarget {

    static final String BUGS_PATH = "/shelf/bugs";
    static final String RESET_PATH = "/shelf/reset";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private final ServerUrl url;
    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    HttpTarget(ServerUrl url) {
        this.url = url;
    }

    @Override
    public List<PlantedBug> bugsOf(String item) {
        URI listing = URI.create(url.base() + BUGS_PATH + "?item="
                + URLEncoder.encode(item, StandardCharsets.UTF_8));
        HttpResponse<String> response = send(HttpRequest.newBuilder(listing).GET());
        if (response.statusCode() != 200 || !isJson(response)) {
            throw new ShelfTrouble(Feedback.listingRefused(url.base(), response.statusCode()));
        }
        return parse(response.body());
    }

    @Override
    public void reset() {
        HttpResponse<String> response = send(HttpRequest.newBuilder(URI.create(url.base() + RESET_PATH))
                .POST(HttpRequest.BodyPublishers.noBody()));
        if (response.statusCode() / 100 != 2) {
            throw new ShelfTrouble(Feedback.resetFailed(url.base(), response.statusCode()));
        }
    }

    @Override
    public void select(PlantedBug bug) {
        CurrentBug.set(bug.id());
    }

    @Override
    public void clearSelection() {
        CurrentBug.clear();
    }

    private HttpResponse<String> send(HttpRequest.Builder request) {
        try {
            return client.send(request.timeout(REQUEST_TIMEOUT).build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException unreachable) {
            throw new ShelfTrouble(Feedback.unreachable(url.base()), unreachable);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ShelfTrouble(Feedback.unreachable(url.base()), interrupted);
        }
    }

    private static boolean isJson(HttpResponse<String> response) {
        return response.headers().firstValue("Content-Type").orElse("").startsWith("application/json");
    }

    private List<PlantedBug> parse(String body) {
        // A JSON array of {id, hidden, hint?}; a hidden bug loses any hint it carries (GRADER-RULE-5).
        Object root;
        try {
            root = JsonPath.from(body).get("$");
        } catch (JsonPathException | IllegalArgumentException notJson) {
            throw new ShelfTrouble(Feedback.listingNotJson(url.base()), notJson);
        }
        if (!(root instanceof List<?> rows)) {
            throw new ShelfTrouble(Feedback.listingNotAnArray(url.base()));
        }
        List<PlantedBug> bugs = new ArrayList<>();
        for (Object row : rows) {
            bugs.add(bug(row));
        }
        return List.copyOf(bugs);
    }

    private PlantedBug bug(Object row) {
        if (!(row instanceof Map<?, ?> fields)
                || !(fields.get("id") instanceof String id) || id.isBlank()
                || !(fields.get("hidden") instanceof Boolean hidden)) {
            throw new ShelfTrouble(Feedback.listedBugIncomplete(url.base()));
        }
        Optional<String> hint = !hidden && fields.get("hint") instanceof String text
                ? Optional.of(text)
                : Optional.empty();
        return new PlantedBug(id, hidden, hint);
    }
}

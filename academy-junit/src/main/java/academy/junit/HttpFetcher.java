package academy.junit;

import io.restassured.path.json.JsonPath;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Signs in the admin user at one server base URI with plain JDK HTTP.
 * That way the learner's REST Assured settings and the engine's bug header never reach the sign-in call; the answer
 * is read with REST Assured's JsonPath, so academy-junit needs no object mapper.
 */
final class HttpFetcher {

    private static final String USERNAME = "admin";
    private static final String PASSWORD = "admin-pass";
    private static final String TOKEN_PATH = "/shelf/auth/token";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private volatile HttpClient client;

    TokenCache.Token fetch(String baseUri) {
        String url = baseUri + TOKEN_PATH;
        String body = "{\"username\":\"" + USERNAME + "\",\"password\":\"" + PASSWORD + "\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response;
        try {
            response = client().send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException unreachable) {
            throw new IllegalStateException("Kalinka could not sign in the systemUnderTest spec: the server at "
                    + baseUri + " is not reachable (" + unreachable + "). Start it with ./academy.", unreachable);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Kalinka: interrupted while signing in the systemUnderTest spec at "
                    + url, interrupted);
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Kalinka could not sign in the systemUnderTest spec: POST " + url
                    + " answered " + response.statusCode() + ".");
        }
        JsonPath json = JsonPath.from(response.body());
        String token = json.getString("token");
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Kalinka could not sign in the systemUnderTest spec: POST " + url
                    + " answered without a token.");
        }
        return new TokenCache.Token(token, json.getLong("expiresIn"));
    }

    private HttpClient client() {
        HttpClient shared = client;
        if (shared == null) {
            synchronized (this) {
                shared = client;
                if (shared == null) {
                    shared = HttpClient.newBuilder()
                            .version(HttpClient.Version.HTTP_1_1)
                            .connectTimeout(Duration.ofSeconds(2))
                            .build();
                    client = shared;
                }
            }
        }
        return shared;
    }
}

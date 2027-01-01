package academy.server.guard;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link LocalhostGuardFilter} itself, without a server: which path the rules
 * see, and what a refusal and a pass leave on the response. Fast enough for PIT to run first.
 */
class LocalhostGuardFilterTest {

    private static final int PORT = 8080;
    private static final String HOST = "localhost:" + PORT;
    private static final String ORIGIN = "http://localhost:" + PORT;

    private final LocalhostGuardFilter filter = new LocalhostGuardFilter();

    /** A FilterChain that records every call. */
    private static final class RecordingChain implements FilterChain {
        final List<ServletRequest> requests = new ArrayList<>();
        final List<ServletResponse> responses = new ArrayList<>();

        @Override
        public void doFilter(ServletRequest request, ServletResponse response) {
            requests.add(request);
            responses.add(response);
        }
    }

    private record Run(MockHttpServletRequest request, MockHttpServletResponse response, RecordingChain chain) {
    }

    @Test
    void exemptionComesFromTheNormalizedServletPathNotTheRawUri() throws Exception {
        MockHttpServletRequest request = request("POST", "/shelf/../api/events/notify", "/api/events/notify", null);
        assertRefused(run(request), "raw /shelf/../api/events/notify, servlet path /api/events/notify, no headers");
    }

    @Test
    void shelfResetWithoutOriginOrClientHeaderPasses() throws Exception {
        assertPassed(run(request("POST", "/shelf/reset", "/shelf/reset", null)), "POST /shelf/reset, no headers");
    }

    @Test
    void pathIsServletPathPlusPathInfo() throws Exception {
        assertPassed(run(request("POST", "/shelf/reset", "", "/shelf/reset")), "servlet path empty, path info /shelf/reset");
        assertPassed(run(request("POST", "/shelf/reset", "/shelf", "/reset")), "servlet path /shelf, path info /reset");
        assertPassed(run(request("POST", "/shelf", "/shelf", null)), "servlet path /shelf, no path info");
        assertRefused(run(request("POST", "/api/shelf", "/api", "/shelf")), "servlet path /api, path info /shelf");
        assertRefused(run(request("POST", "/shelfx/reset", "/shelfx/reset", null)), "/shelfx/reset is not /shelf");
    }

    @Test
    void stateChangeOutsideShelfNeedsOriginAndClientHeader() throws Exception {
        assertRefused(run(request("POST", "/api/events/notify", "/api/events/notify", null)), "no headers");
        MockHttpServletRequest originOnly = request("POST", "/api/events/notify", "/api/events/notify", null);
        originOnly.addHeader("Origin", ORIGIN);
        assertRefused(run(originOnly), "Origin only");
        MockHttpServletRequest clientOnly = request("POST", "/api/events/notify", "/api/events/notify", null);
        clientOnly.addHeader(LocalhostGuardFilter.CLIENT_HEADER, "academy-junit");
        assertRefused(run(clientOnly), "client header only");

        MockHttpServletRequest both = request("POST", "/api/events/notify", "/api/events/notify", null);
        both.addHeader("Origin", ORIGIN);
        both.addHeader(LocalhostGuardFilter.CLIENT_HEADER, "academy-junit");
        assertPassed(run(both), "Origin and client header");
    }

    @Test
    void foreignHostOrOriginIsRefusedEvenOnShelf() throws Exception {
        MockHttpServletRequest foreignHost = request("GET", "/shelf/books/1", "/shelf/books/1", null);
        foreignHost.removeHeader("Host");
        foreignHost.addHeader("Host", "evil.example:" + PORT);
        assertRefused(run(foreignHost), "GET /shelf/books/1 with a foreign Host");

        MockHttpServletRequest foreignOrigin = request("POST", "/shelf/reset", "/shelf/reset", null);
        foreignOrigin.addHeader("Origin", "http://evil.example");
        assertRefused(run(foreignOrigin), "POST /shelf/reset with a foreign Origin");

        MockHttpServletRequest otherPort = request("GET", "/api/progress", "/api/progress", null);
        otherPort.setLocalPort(PORT + 1);
        assertRefused(run(otherPort), "Host port differs from the local port");
    }

    @Test
    void safeRequestWithLocalHostPasses() throws Exception {
        assertPassed(run(request("GET", "/api/progress", "/api/progress", null)), "GET /api/progress");
    }

    @Test
    void theHealthEndpointAndTheShelfNameTheServerWhenTheyPass() throws Exception {
        for (String path : List.of("/actuator/health", "/actuator/health/liveness", "/shelf", "/shelf/books/1")) {
            Run run = run(request("GET", path, path, null));

            assertPassed(run, "GET " + path);
            assertThat(run.response().getHeader("X-Academy-Identity")).as("identity on GET %s", path)
                    .isEqualTo("kalinka");
        }
    }

    @Test
    void aRefusalOnTheShelfStillNamesTheServer() throws Exception {
        MockHttpServletRequest foreignOrigin = request("POST", "/shelf/reset", "/shelf/reset", null);
        foreignOrigin.addHeader("Origin", "http://evil.example");

        Run run = run(foreignOrigin);

        assertRefused(run, "POST /shelf/reset with a foreign Origin");
        assertThat(run.response().getHeader("X-Academy-Identity")).as("identity on the refusal").isEqualTo("kalinka");
    }

    @Test
    void otherPathsDoNotNameTheServer() throws Exception {
        for (String path : List.of("/api/progress", "/actuator/healthy", "/actuator", "/index.html")) {
            Run run = run(request("GET", path, path, null));

            assertThat(run.response().getHeader("X-Academy-Identity")).as("identity on GET %s", path).isNull();
        }
    }

    @Test
    void controlCharactersNeverReachTheLog() {
        assertThat(LocalhostGuardFilter.forLog("/api/x\r\nFAKE guard line")).isEqualTo("/api/x??FAKE guard line");
        assertThat(LocalhostGuardFilter.forLog("a\tb\u0000c\u001bd\u007fe f")).isEqualTo("a?b?c?d?e?f");
        assertThat(LocalhostGuardFilter.forLog("/shelf/books/1?q=a b")).isEqualTo("/shelf/books/1?q=a b");
        assertThat(LocalhostGuardFilter.forLog(null)).isEmpty();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void aRefusedPathWithCrLfIsLoggedOnOneLine(CapturedOutput output) throws Exception {
        MockHttpServletRequest request = request("POST", "/api/x", "/api/x\r\nFAKE forged entry", null);
        assertRefused(run(request), "POST with CR LF in the path");

        assertThat(output.getAll()).contains("guard refused POST /api/x??FAKE forged entry")
                .doesNotContain("\r\nFAKE").doesNotContain("\nFAKE");
    }

    private static MockHttpServletRequest request(String method, String uri, String servletPath, String pathInfo) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setServletPath(servletPath);
        request.setPathInfo(pathInfo);
        request.setLocalPort(PORT);
        request.addHeader("Host", HOST);
        return request;
    }

    private Run run(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request, response, chain);
        return new Run(request, response, chain);
    }

    private static void assertRefused(Run run, String what) throws Exception {
        assertThat(run.chain().requests).as("chain calls for %s", what).isEmpty();
        assertThat(run.response().getStatus()).as("status for %s", what).isEqualTo(403);
        assertThat(run.response().getHeader("Content-Length")).as("Content-Length for %s", what).isEqualTo("0");
        assertThat(run.response().getContentAsByteArray()).as("body for %s", what).isEmpty();
        assertThat(run.response().isCommitted()).as("refusal committed for %s", what).isTrue();
    }

    private static void assertPassed(Run run, String what) throws Exception {
        assertThat(run.chain().requests).as("chain calls for %s", what).containsExactly(run.request());
        assertThat(run.chain().responses).as("chain response for %s", what).containsExactly(run.response());
        assertThat(run.response().getStatus()).as("status for %s", what).isEqualTo(200);
        assertThat(run.response().getHeader("Content-Length")).as("Content-Length for %s", what).isNull();
        assertThat(run.response().getContentAsByteArray()).as("body for %s", what).isEmpty();
        assertThat(run.response().isCommitted()).as("nothing written for %s", what).isFalse();
    }
}

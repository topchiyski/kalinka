package academy.server.request;

import academy.server.LogLines;
import academy.testkit.TestCase;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

/** One line per request: the method, the path, the status and the time; never the query string or a body. */
class RequestLogFilterTest {

    final RequestLogFilter filter = new RequestLogFilter();

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-02")
    void anAnsweredRequestIsOneDebugLineWithMethodPathStatusAndTime() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/progress");

        try (LogLines log = LogLines.of(RequestLogFilter.class)) {
            filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

            assertThat(log.lines()).singleElement()
                    .satisfies(line -> assertThat(line.getLevel()).as("level").isEqualTo(Level.DEBUG))
                    .extracting(ILoggingEvent::getFormattedMessage).asString()
                    .matches("request GET /api/progress answered 200 in \\d+ ms");
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-02")
    void aServerErrorIsAnInfoLine() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/progress/reset");

        try (LogLines log = LogLines.of(RequestLogFilter.class)) {
            filter.doFilter(request, new MockHttpServletResponse(),
                    (_, answer) -> ((HttpServletResponse) answer).setStatus(503));

            assertThat(log.at(Level.INFO)).singleElement().asString()
                    .matches("request POST /api/progress/reset answered 503 in \\d+ ms");
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-03")
    void theQueryStringNeverReachesTheLine() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/progress");
        request.setQueryString("token=a1b2c3d4&plan=week");

        try (LogLines log = LogLines.of(RequestLogFilter.class)) {
            filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

            assertThat(log.lines()).singleElement().extracting(ILoggingEvent::getFormattedMessage).asString()
                    .doesNotContain("token", "a1b2c3d4", "plan", "?");
        }
    }
}

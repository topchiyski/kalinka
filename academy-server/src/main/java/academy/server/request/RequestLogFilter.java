package academy.server.request;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/**
 * Writes one line per request that passed the localhost guard: the method, the path without its query string, the
 * status and the milliseconds; never a body. At debug level for an answer below 500, at information level for a
 * server error.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
class RequestLogFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(RequestLogFilter.class);
    private static final int SERVER_ERROR = 500;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long started = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            log(request.getMethod(), printable(request.getRequestURI()), response.getStatus(),
                    Duration.ofNanos(System.nanoTime() - started).toMillis());
        }
    }

    private static void log(String method, String path, int status, long millis) {
        if (status >= SERVER_ERROR) {
            LOG.info("request {} {} answered {} in {} ms", method, path, status, millis);
        } else {
            LOG.debug("request {} {} answered {} in {} ms", method, path, status, millis);
        }
    }

    // As the guard's own log lines: no character outside printable ASCII, so a path cannot forge a log line.
    private static String printable(String text) {
        return text.replaceAll("[^\\x20-\\x7E]", "?");
    }
}

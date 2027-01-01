package academy.server.guard;

import academy.shelf.ShelfApi;
import academy.shelf.guard.GuardRules;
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
import java.util.Collections;
import java.util.List;

/**
 * Applies {@link GuardRules} as the first filter on every request, static files and actuator included.
 * It answers a refused request with {@code 403}, no body and no {@code Access-Control-Allow-*} header (SECURITY-04); on
 * the health endpoint and the Shelf it first sends the identity header, so a client can tell Kalinka from another
 * program even when the guard refuses it.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LocalhostGuardFilter extends OncePerRequestFilter {

    static final String CLIENT_HEADER = "X-Academy-Client";
    private static final String HEALTH = "/actuator/health";
    private static final Logger LOG = LoggerFactory.getLogger(LocalhostGuardFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (namesTheServer(path(request))) {
            response.setHeader(ShelfApi.IDENTITY_HEADER, ShelfApi.IDENTITY);
        }
        List<String> origins = Collections.list(request.getHeaders("Origin"));
        if (GuardRules.allows(request.getMethod(), path(request), request.getHeader("Host"), origins,
                request.getHeader(CLIENT_HEADER), request.getLocalPort())) {
            chain.doFilter(request, response);
            return;
        }
        LOG.warn("guard refused {} {}", forLog(request.getMethod()), forLog(path(request)));
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentLength(0);
        response.flushBuffer();
    }

    private static boolean namesTheServer(String path) {
        // A client checks these paths to know it reached Kalinka: the health endpoint and the Shelf.
        return path.equals(HEALTH) || path.startsWith(HEALTH + "/") || GuardRules.isShelf(path);
    }

    /**
     * Makes a request value safe for one log line: every character outside printable ASCII, CR and LF included,
     * becomes {@code ?}, so a request cannot forge a second log line.
     */
    static String forLog(String value) {
        return value == null ? "" // a missing header value logs as empty; LocalhostGuardFilterTest pins forLog(null)
                : value.replaceAll("[^\\x20-\\x7E]", "?");
    }

    private static String path(HttpServletRequest request) {
        // The decoded, normalized path, so /shelf/../api counts as /api. The servlet path is never null, at most "".
        String pathInfo = request.getPathInfo();
        return request.getServletPath() + (pathInfo == null ? "" : pathInfo);
    }
}

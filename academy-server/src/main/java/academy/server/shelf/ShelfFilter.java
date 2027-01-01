package academy.server.shelf;

import academy.shelf.ShelfApi;
import academy.shelf.ShelfRequest;
import academy.shelf.ShelfResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Serves the Shelf in this server.
 * It turns a servlet request into a {@link ShelfRequest}, asks {@link ShelfApi}, and writes the
 * {@link ShelfResponse} back as it is, deciding nothing: every status, header and byte comes
 * from the Shelf, and the request never reaches Spring MVC.
 */
final class ShelfFilter extends HttpFilter {

    private final ShelfApi shelf;

    ShelfFilter(ShelfApi shelf) {
        this.shelf = shelf;
    }

    @Override
    protected void doFilter(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException {
        write(shelf.answer(shelfRequest(request)), response);
    }

    private static ShelfRequest shelfRequest(HttpServletRequest request) throws IOException {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        for (String name : Collections.list(request.getHeaderNames())) {
            headers.put(name, Collections.list(request.getHeaders(name)));
        }
        // The request URI as sent: still percent-encoded, path parameters kept, so the Shelf reads
        // the path the way it always did, not as the container normalized it.
        return new ShelfRequest(request.getMethod(), request.getRequestURI(),
                Optional.ofNullable(request.getQueryString()).orElse(""), headers,
                request.getInputStream().readAllBytes());
    }

    private static void write(ShelfResponse answer, HttpServletResponse response) throws IOException {
        response.setStatus(answer.status());
        answer.headers().forEach(response::setHeader);
        byte[] body = answer.body();
        response.setContentLength(body.length);
        response.getOutputStream().write(body);
    }
}

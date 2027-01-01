package academy.junit;

import io.restassured.filter.FilterContext;
import io.restassured.filter.OrderedFilter;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

import java.util.Objects;

/**
 * Adds the admin bearer token to each request of the default systemUnderTest spec (FUNCTIONAL-REQUIREMENT-11).
 * The {@code Authorization: Bearer <admin token>} header is added only when the request has no such header yet, and
 * the token is fetched on the first request, so a test that sends nothing never contacts the server.
 */
final class TokenFilter implements OrderedFilter {

    private static final String AUTHORIZATION = "Authorization";

    private final TokenCache cache;
    private final String baseUri;

    TokenFilter(TokenCache cache, String baseUri) {
        this.cache = Objects.requireNonNull(cache, "cache");
        this.baseUri = Objects.requireNonNull(baseUri, "baseUri");
    }

    @Override
    public Response filter(FilterableRequestSpecification request, FilterableResponseSpecification response,
                           FilterContext context) {
        if (!request.getHeaders().hasHeaderWithName(AUTHORIZATION)) {
            request.header(AUTHORIZATION, "Bearer " + cache.token(baseUri));
        }
        return context.next(request, response);
    }

    /** Before the learner's own filters, which then see the header (for example a logging filter). */
    @Override
    public int getOrder() {
        return HIGHEST_PRECEDENCE + 100;
    }
}

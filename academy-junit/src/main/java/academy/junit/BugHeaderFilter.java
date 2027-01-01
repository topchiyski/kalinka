package academy.junit;

import academy.junit.spi.CurrentBug;
import io.restassured.filter.FilterContext;
import io.restassured.filter.OrderedFilter;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

/**
 * Adds {@code X-Academy-Bug} from {@link CurrentBug} at request time (the seam for the grading engine).
 * The holder is read per request, so a spec built before a bug run still selects that
 * bug; with nothing set, no header is sent.
 */
final class BugHeaderFilter implements OrderedFilter {

    @Override
    public Response filter(FilterableRequestSpecification request, FilterableResponseSpecification response,
                           FilterContext context) {
        CurrentBug.get().ifPresent(bug -> request.replaceHeader(CurrentBug.HEADER, bug));
        return context.next(request, response);
    }

    @Override
    public int getOrder() {
        return HIGHEST_PRECEDENCE + 100;
    }
}

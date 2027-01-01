package academy.junit;

import academy.junit.spi.ServerUrl;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

/** Builds the systemUnderTest specs of FUNCTIONAL-REQUIREMENT-11 and FUNCTIONAL-REQUIREMENT-12. */
final class ShelfSpecifications {

    private static final String BASE_PATH = "/shelf";

    private ShelfSpecifications() {
    }

    /** Base URI, base path /shelf, JSON, the bug header filter and the admin token filter. */
    static RequestSpecification admin(ServerUrl url, TokenCache tokens) {
        return builder(url).addFilter(new TokenFilter(tokens, url.base())).build();
    }

    /** The same spec without the token (@Anonymous). */
    static RequestSpecification anonymous(ServerUrl url) {
        return builder(url).build();
    }

    private static RequestSpecBuilder builder(ServerUrl url) {
        return new RequestSpecBuilder()
                .setBaseUri(url.base())
                .setBasePath(BASE_PATH)
                .setContentType(ContentType.JSON)
                .addFilter(new BugHeaderFilter());
    }
}

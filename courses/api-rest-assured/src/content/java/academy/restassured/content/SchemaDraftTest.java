package academy.restassured.content;

import academy.junit.spi.ServerUrl;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchema;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * What REST Assured's JSON schema validator does with a schema written for a draft newer than
 * draft-04, against book 3 of the Shelf, whose stock is 7. The course's own schemas stay on
 * draft-04.
 */
@ExtendWith(ProofShelf.class)
class SchemaDraftTest {

    /** Breaks book 3 with "const", a keyword that draft-04 does not have. */
    static final String NEWER_DRAFT = """
            {
              "$schema": "https://json-schema.org/draft/2020-12/schema",
              "type": "object",
              "properties": { "stock": { "const": 8 } }
            }
            """;

    /** Breaks book 3 with "maximum", a keyword that draft-04 has. */
    static final String DRAFT_FOUR = """
            {
              "$schema": "http://json-schema.org/draft-04/schema#",
              "type": "object",
              "properties": { "stock": { "maximum": 6 } }
            }
            """;

    @Test
    void aKeywordThatDraftFourDoesNotHaveIsIgnored() {
        assertThat(matchesJsonSchema(NEWER_DRAFT).matches(bookThree()))
                .as("book 3 matches a schema whose only failing keyword is the newer draft's const").isTrue();
    }

    @Test
    void aKeywordThatDraftFourHasIsApplied() {
        assertThat(matchesJsonSchema(DRAFT_FOUR).matches(bookThree()))
                .as("book 3, stock 7, does not match a draft-04 schema with maximum 6").isFalse();
    }

    private static String bookThree() {
        RequestSpecification shelf = new RequestSpecBuilder().setBaseUri(System.getProperty(ServerUrl.PROPERTY))
                .setBasePath("/shelf").build();
        return given().spec(shelf).when().get("/books/3").then().statusCode(200).extract().asString();
    }
}

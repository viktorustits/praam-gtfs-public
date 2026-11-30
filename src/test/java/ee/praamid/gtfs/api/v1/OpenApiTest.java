package ee.praamid.gtfs.api.v1;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;

import ee.praamid.gtfs.datasource.v1.praamid.MockPraamidApi;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.ValidatableResponse;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The API documentation: the OpenAPI document describes the feed endpoint as the resource answers
 * it, and Swagger UI is served to read it in.
 */
@QuarkusTest
@WithTestResource(MockPraamidApi.class)
class OpenApiTest {

  private static final String FEED = "paths.'/v1/gtfs'.get";

  @Test
  void documentsTheApplication() {
    openApi()
        .body("info.title", equalTo("praam-gtfs"))
        .body("info.version", equalTo("1.0"));
  }

  @Test
  void documentsTheFeedAsABinaryZip() {
    openApi()
        .body(FEED + ".tags", equalTo(List.of("GTFS")))
        .body(FEED + ".responses.'200'.content", hasKey(GtfsResource.ZIP))
        .body(FEED + ".responses.'200'.content.'application/zip'.schema.format", equalTo("binary"))
        .body(FEED + ".responses.'200'.headers", hasKey("Content-Disposition"));
  }

  @Test
  void documentsTheErrorAnswer() {
    openApi().body(FEED + ".responses.'500'.content", hasKey("text/plain"));
  }

  @Test
  void servesSwaggerUi() {
    given().when().get("/q/swagger-ui/")
        .then().statusCode(200).body(containsString("swagger-ui"));
  }

  private static ValidatableResponse openApi() {
    return given().queryParam("format", "json").when().get("/q/openapi").then().statusCode(200);
  }
}

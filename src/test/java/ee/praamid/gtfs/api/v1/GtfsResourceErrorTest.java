package ee.praamid.gtfs.api.v1;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;

import ee.praamid.gtfs.datasource.v1.praamid.MockPraamidApi;
import io.quarkus.test.common.ResourceArg;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

/**
 * The endpoint over real HTTP while the Praamid API is down: answered as the OpenAPI document
 * says, by the exception mappers the container registers.
 */
@QuarkusTest
@WithTestResource(value = MockPraamidApi.class,
    initArgs = @ResourceArg(name = MockPraamidApi.DOWN, value = "true"))
class GtfsResourceErrorTest {

  /** A server error, its plain-text body starting with the code to search the logs by. */
  @Test
  void answersAnUnavailableSourceWithServerErrorNamingItsCode() {
    given().when().get("/v1/gtfs").then()
        .statusCode(500)
        .contentType(ContentType.TEXT)
        .body(startsWith("[GTFS-003] The timetable source is unavailable"));
  }

  /** A failure is not cached: every request asks the source again, and is answered once it is back. */
  @Test
  void asksTheSourceAgainOnTheNextRequest() {
    MockPraamidApi.clearRequests();

    given().when().get("/v1/gtfs").then().statusCode(500);
    given().when().get("/v1/gtfs").then().statusCode(500);

    assertEquals(2, MockPraamidApi.requests().stream()
        .filter(request -> request.path().equals("/online/directions"))
        .count());
  }
}

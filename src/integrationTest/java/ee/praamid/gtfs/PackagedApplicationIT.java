package ee.praamid.gtfs;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import ee.praamid.gtfs.datasource.v1.praamid.MockPraamidApi;
import io.quarkus.test.common.ResourceArg;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusIntegrationTest;
import io.restassured.response.Response;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The application as packaged, run as a process of its own against {@link MockPraamidApi}: the JAR
 * with {@code ./gradlew quarkusIntTest}, the native executable with {@code ./gradlew testNative}.
 *
 * <p>Its point is the native executable, where whatever OneBusAway GTFS does by reflection works
 * only if it was registered at build time (build.gradle, generateNativeImageMetadata). Building a
 * feed goes through all of it: the Praamid client, the conversion, and OneBusAway writing every
 * file of the archive.
 *
 * <p>The feed is today's, so the mock moves its recording to start today: every file has records
 * whenever the test runs.
 */
@QuarkusIntegrationTest
@WithTestResource(value = MockPraamidApi.class,
    initArgs = @ResourceArg(name = MockPraamidApi.STARTING_TODAY, value = "true"))
class PackagedApplicationIT {

  @Test
  void servesTheFeedAsZip() {
    Response response = given().get("/v1/gtfs");

    assertEquals(200, response.statusCode(), response.asString());
    assertEquals("application/zip", response.contentType());
  }

  /** A header row and at least one record in each: OneBusAway wrote every entity's fields. */
  @Test
  void everyFeedFileHasRecords() {
    Map<String, String> archive = ZipContents.read(given().get("/v1/gtfs").asByteArray());

    assertEquals(ZipContents.FEED_FILES, archive.keySet().stream().sorted().toList());
    assertEquals(List.of(), ZipContents.feedFilesWithoutRecords(archive));
  }
}

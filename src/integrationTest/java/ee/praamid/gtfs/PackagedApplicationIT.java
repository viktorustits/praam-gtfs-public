package ee.praamid.gtfs;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.datasource.v1.praamid.MockPraamidApi;
import io.quarkus.test.common.ResourceArg;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusIntegrationTest;
import io.restassured.response.Response;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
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

  private static final List<String> FEED_FILES = List.of("feed_info.txt", "agency.txt",
      "stops.txt", "routes.txt", "trips.txt", "stop_times.txt", "calendar_dates.txt");

  @Test
  void servesTheFeedAsZip() {
    Response response = given().get("/v1/gtfs");

    assertEquals(200, response.statusCode(), response.asString());
    assertEquals("application/zip", response.contentType());
  }

  /** A header row and at least one record in each: OneBusAway wrote every entity's fields. */
  @Test
  void everyFeedFileHasRecords() {
    Map<String, String> archive = archive(given().get("/v1/gtfs").asByteArray());

    assertEquals(FEED_FILES.stream().sorted().toList(),
        archive.keySet().stream().sorted().toList());
    archive.forEach((file, content) -> {
      List<String> lines = content.lines().toList();
      assertTrue(lines.size() > 1, file + " has no records");
      assertFalse(lines.get(1).replace(",", "").isBlank(), file + " has an empty first record");
    });
  }

  private static Map<String, String> archive(byte[] zip) {
    Map<String, String> files = new LinkedHashMap<>();
    try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
      for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
        files.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
      }
    } catch (IOException e) {
      throw new AssertionError("The response is not a zip archive", e);
    }
    return files;
  }
}

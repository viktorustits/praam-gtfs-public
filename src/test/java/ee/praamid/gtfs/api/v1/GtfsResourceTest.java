package ee.praamid.gtfs.api.v1;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.storage.FileStorageConfig;
import ee.praamid.gtfs.datasource.v1.praamid.MockPraamidApi;
import io.quarkus.test.common.ResourceArg;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;

/**
 * The endpoint over real HTTP, with the application's {@code PraamidOnlineClient} talking to
 * {@link MockPraamidApi} instead of the live Praamid service.
 *
 * <p>Only what the resource itself is responsible for is checked: that the request succeeds, the
 * response is a downloadable zip, and the archive holds the feed's files. What the files say is
 * the business of the service and converter tests.
 *
 * <p>The feed is today's, so the mock moves its recording to start today: the archive has sailings
 * whenever the test runs.
 */
@QuarkusTest
@WithTestResource(value = MockPraamidApi.class,
    initArgs = @ResourceArg(name = MockPraamidApi.STARTING_TODAY, value = "true"))
class GtfsResourceTest {

  private static final List<String> FEED_FILES = List.of("agency.txt", "stops.txt",
      "routes.txt", "trips.txt", "stop_times.txt", "calendar_dates.txt");

  @Inject
  FileStorageConfig storageConfig;

  @Test
  void answersTheRequest() {
    assertEquals(200, get().statusCode());
  }

  @Test
  void servesZip() {
    assertEquals("application/zip", get().contentType());
  }

  /** Named so that a browser, and anything else honouring the header, saves it as gtfs.zip. */
  @Test
  void offersItForDownloadAsGtfsZip() {
    assertEquals("attachment; filename=\"gtfs.zip\"", get().header("Content-Disposition"));
  }

  @Test
  void archiveHoldsEveryFeedFileAndNoneIsEmpty() {
    Map<String, String> archive = archive(get());

    for (String file : FEED_FILES) {
      assertTrue(archive.containsKey(file), file + " missing, archive held " + archive.keySet());
      assertFalse(archive.get(file).isBlank(), file + " is empty");
    }
  }

  /**
   * A copy of every archive served is kept in the configured directory, byte for byte. Only copies
   * written by this run count: the directory outlives it, and holds the same archive from an
   * earlier run the same day.
   */
  @Test
  void savesTheServedArchiveToDisk() throws IOException {
    byte[] served = get().asByteArray();
    Instant runStarted = Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime());

    try (var files = Files.list(storageConfig.local().directory().orElseThrow())) {
      List<Path> zips = files.filter(f -> f.getFileName().toString().endsWith(".zip"))
          .filter(f -> !modified(f).isBefore(runStarted))
          .toList();
      assertTrue(zips.stream().anyMatch(zip -> java.util.Arrays.equals(served, readAll(zip))),
          "no archive saved by this run matches the one served, it saved " + zips);
    }
  }

  private static Instant modified(Path file) {
    try {
      return Files.getLastModifiedTime(file).toInstant();
    } catch (IOException e) {
      throw new AssertionError("could not read the time of " + file, e);
    }
  }

  private static byte[] readAll(Path file) {
    try {
      return Files.readAllBytes(file);
    } catch (IOException e) {
      throw new AssertionError("could not read " + file, e);
    }
  }

  private static Response get() {
    return given().when().get("/v1/gtfs");
  }

  private static Map<String, String> archive(Response response) {
    Map<String, String> files = new LinkedHashMap<>();
    try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(response.asByteArray()))) {
      for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
        files.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
      }
    } catch (IOException e) {
      throw new AssertionError("the response body was not a readable zip", e);
    }
    assertFalse(files.isEmpty(), "the archive was empty");
    return files;
  }
}

package ee.praamid.gtfs.api.v1;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.ZipContents;
import ee.praamid.gtfs.storage.FileStorageConfig;
import ee.praamid.gtfs.datasource.v1.praamid.MockPraamidApi;
import io.quarkus.test.common.ResourceArg;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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

  /** Every file the feed is made of, and nothing else, each with records under its header. */
  @Test
  void archiveHoldsEveryFeedFileWithRecords() {
    Map<String, String> archive = ZipContents.read(get().asByteArray());

    assertEquals(ZipContents.FEED_FILES, archive.keySet().stream().sorted().toList());
    assertEquals(List.of(), ZipContents.feedFilesWithoutRecords(archive));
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
}

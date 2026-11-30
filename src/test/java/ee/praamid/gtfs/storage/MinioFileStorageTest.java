package ee.praamid.gtfs.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.minio.GetObjectArgs;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.Result;
import io.minio.StatObjectArgs;
import io.minio.messages.Item;
import java.io.InputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * The MinIO storage against a real MinIO-compatible server, Silo (pgsty/silo, the maintained fork
 * of MinIO's community server), started in a container; these tests are skipped where Docker is
 * not running. How copies are kept is {@link AbstractFileStorage}'s, tested in full
 * through {@link LocalFileStorageTest}: here, that MinIO does each part of it.
 *
 * <p>Each test has a bucket of its own. Object times are the server's, so ages are not set by
 * hand as they are locally: the clock given is used only for keys.
 */
class MinioFileStorageTest {

  private static final Instant NOW = Instant.parse("2026-11-23T12:00:00.123Z");
  private static final byte[] OLD = {1, 1, 1, 1};
  private static final byte[] NEW = {2, 2, 2, 2};

  /** Silo keeps MinIO's API and {@code MINIO_*} settings; only its executable is renamed. */
  private static final String IMAGE = "pgsty/silo:RELEASE.2026-11-12T00-00-00Z";
  private static final int PORT = 9000;
  private static final String USER = "storage-test";
  private static final String PASSWORD = "storage-test-secret";

  private static GenericContainer<?> minio;

  private String bucket;
  private MinioClient client;

  @BeforeEach
  void useANewBucket() {
    bucket = "test-" + UUID.randomUUID();
  }

  @AfterAll
  static void stopMinio() {
    if (minio != null) {
      minio.stop();
    }
  }

  /** Tracing must never be the reason a request fails, nor a cleanup the reason the job does. */
  @Test
  void reportsWhatItCannotSaveWhenTheServerIsDownInsteadOfThrowing() {
    FileStorage storage = new MinioFileStorage(
        StubFileStorageConfig.enabledInMinio("http://localhost:1", "gtfs", "key", "secret"), clock(NOW));

    assertEquals(Optional.empty(), storage.save("a.zip", NEW));
    storage.cleanUp();
  }

  /** The bucket is made on the first save, as a directory is locally. */
  @Test
  void savesTheContentUnderTheNamePrefixedWithTheTimeSaved() throws Exception {
    String key = storage(clock(NOW)).save("a.zip", NEW).orElseThrow();

    assertEquals("20261123T120000.123Z_a.zip", key);
    assertArrayEquals(NEW, read(key));
  }

  @Test
  void savesUnderADayPrefixWhenKeptForMoreThanADay() throws Exception {
    String key = storage(config().withDays(3), clock(NOW)).save("a.zip", NEW).orElseThrow();

    assertEquals("2026-11-23/20261123T120000.123Z_a.zip", key);
    assertArrayEquals(NEW, read(key));
  }

  /** Two saves in the same millisecond: the key taken is found, and the next suffix used. */
  @Test
  void keepsEveryChangeAsAnObjectOfItsOwn() throws Exception {
    FileStorage storage = storage(clock(NOW));

    storage.save("a.zip", OLD);
    storage.save("a.zip", NEW);

    assertEquals(List.of("20261123T120000.123Z_a-1.zip", "20261123T120000.123Z_a.zip"), keys());
    assertArrayEquals(OLD, read("20261123T120000.123Z_a.zip"));
  }

  @Test
  void savingTheSameContentAgainKeepsTheOneObject() throws Exception {
    FileStorage storage = storage(clock(NOW));

    storage.save("a.zip", NEW);
    storage.save("a.zip", NEW);

    assertEquals(List.of("20261123T120000.123Z_a.zip"), keys());
  }

  /** Copied onto itself on the server, the object gets a new last-modified time, and its content stays. */
  @Test
  void savingTheSameContentAgainTouchesTheObject() throws Exception {
    MutableClock clock = new MutableClock(NOW);
    FileStorage storage = storage(clock);
    String key = storage.save("a.zip", NEW).orElseThrow();
    Instant written = modified(key);
    Thread.sleep(1100); // the server's times are to the second

    clock.advance(AbstractFileStorage.TOUCH_INTERVAL);
    storage.save("a.zip", NEW);

    assertTrue(modified(key).isAfter(written), "not touched: still " + written);
    assertArrayEquals(NEW, read(key));
    assertEquals(List.of(key), keys());
  }

  @Test
  void savingTheSameContentAgainAfterItsObjectIsGoneWritesItAgain() throws Exception {
    MutableClock clock = new MutableClock(NOW);
    FileStorage storage = storage(clock);
    String first = storage.save("a.zip", NEW).orElseThrow();
    client().removeObject(RemoveObjectArgs.builder().bucket(bucket).object(first).build());

    clock.advance(AbstractFileStorage.TOUCH_INTERVAL);
    String second = storage.save("a.zip", NEW).orElseThrow();

    assertArrayEquals(NEW, read(second));
  }

  /** Over the limit, the oldest go first; the newest stays. */
  @Test
  void cleanUpOverTheMaxSizeDeletesTheOldestObjects() throws Exception {
    MutableClock clock = new MutableClock(NOW);
    FileStorage unlimited = storage(clock);
    for (byte[] content : List.of(new byte[] {1, 1, 1, 1}, new byte[] {2, 2, 2, 2}, new byte[] {3, 3, 3, 3})) {
      unlimited.save("a.zip", content);
      clock.advance(Duration.ofSeconds(1));
      Thread.sleep(1100); // so the server's times tell them apart
    }

    storage(config().withMaxSize(10), clock).cleanUp();

    assertEquals(List.of("20261123T120001.123Z_a.zip", "20261123T120002.123Z_a.zip"), keys());
  }

  /** Past the retention, judged by the server's time: a day ahead of it, everything has expired but nothing new. */
  @Test
  void cleanUpDeletesObjectsPastTheRetention() throws Exception {
    storage(clock(NOW)).save("a.zip", NEW);

    storage(clock(Instant.now().plus(Duration.ofDays(1)).plusSeconds(60))).cleanUp();

    assertEquals(List.of(), keys());
  }

  /** Only the storage's own keys: other prefixes in the bucket are left alone. */
  @Test
  void cleanUpLeavesOtherKeysAlone() throws Exception {
    FileStorage storage = storage(clock(NOW));
    storage.save("a.zip", NEW);
    client().putObject(PutObjectArgs.builder().bucket(bucket).object("other/stale.zip").data(OLD, OLD.length).build());

    storage(clock(Instant.now().plus(Duration.ofDays(30)))).cleanUp();

    assertEquals(List.of("other/stale.zip"), keys());
  }

  @Test
  void cleanUpOfAMissingBucketDoesNothing() {
    storage(clock(NOW)).cleanUp();
  }

  private StubFileStorageConfig config() {
    return StubFileStorageConfig.enabledInMinio(url(), bucket, USER, PASSWORD);
  }

  private FileStorage storage(Clock clock) {
    return storage(config(), clock);
  }

  private static FileStorage storage(StubFileStorageConfig config, Clock clock) {
    return new MinioFileStorage(config, clock);
  }

  /** The one server's URL; started for the first test that needs it, which is skipped without Docker. */
  private static synchronized String url() {
    assumeTrue(DockerClientFactory.instance().isDockerAvailable(), "Docker is not running");
    if (minio == null) {
      minio = new GenericContainer<>(IMAGE)
          .withCommand("silo", "server", "/data")
          .withEnv("MINIO_ROOT_USER", USER)
          .withEnv("MINIO_ROOT_PASSWORD", PASSWORD)
          .withExposedPorts(PORT)
          .waitingFor(Wait.forHttp("/minio/health/live").forPort(PORT));
      minio.start();
    }
    return "http://" + minio.getHost() + ":" + minio.getMappedPort(PORT);
  }

  private MinioClient client() {
    if (client == null) {
      client = MinioClient.builder().endpoint(url()).credentials(USER, PASSWORD).build();
    }
    return client;
  }

  private byte[] read(String key) throws Exception {
    try (InputStream in = client().getObject(GetObjectArgs.builder().bucket(bucket).object(key).build())) {
      return in.readAllBytes();
    }
  }

  private Instant modified(String key) throws Exception {
    return client().statObject(StatObjectArgs.builder().bucket(bucket).object(key).build())
        .lastModified().toInstant();
  }

  /** Every key in the bucket, sorted. */
  private List<String> keys() throws Exception {
    List<String> keys = new ArrayList<>();
    for (Result<Item> item : client().listObjects(ListObjectsArgs.builder().bucket(bucket).recursive(true).build())) {
      keys.add(item.get().objectName());
    }
    return keys.stream().sorted().toList();
  }

  private static Clock clock(Instant now) {
    return Clock.fixed(now, ZoneOffset.UTC);
  }

}

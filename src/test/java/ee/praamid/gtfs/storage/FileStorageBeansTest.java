package ee.praamid.gtfs.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.logging.ApplicationException;
import ee.praamid.gtfs.logging.ApplicationError;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which storage the configuration gets: the one its type names, or none. */
class FileStorageBeansTest {

  private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-23T12:00:00Z"), ZoneOffset.UTC);
  private static final byte[] CONTENT = {1, 2, 3};

  @TempDir
  Path dir;

  @Test
  void keepsCopiesLocallyForTheLocalType() {
    FileStorage storage = FileStorageBeans.create(StubFileStorageConfig.enabledIn(dir), CLOCK);

    assertInstanceOf(LocalFileStorage.class, storage);
    assertTrue(Files.exists(dir.resolve(storage.save("a.zip", CONTENT).orElseThrow())));
  }

  /** Made without reaching the server: one that is down must not stop the application. */
  @Test
  void keepsCopiesInMinioForTheMinioType() {
    FileStorage storage = FileStorageBeans.create(
        StubFileStorageConfig.enabledInMinio("http://localhost:1", "gtfs", "key", "secret"), CLOCK);

    assertInstanceOf(MinioFileStorage.class, storage);
  }

  /** Off when not configured at all: nothing else needed. */
  @Test
  void savesNothingWhenDisabled() {
    FileStorage storage = FileStorageBeans.create(StubFileStorageConfig.disabled(), CLOCK);

    assertSame(FileStorage.disabled(), storage);
    assertEquals(Optional.empty(), storage.save("a.zip", CONTENT));
    storage.cleanUp();
  }

  /** A bad configuration must not stop the application: storage turns itself off instead. */
  @Test
  void savesNothingWhenMisconfigured() {
    assertSame(FileStorage.disabled(),
        FileStorageBeans.create(StubFileStorageConfig.enabledIn(dir).withDays(0), CLOCK));
  }

  @Test
  void savesNothingWhenTheTypeInUseIsNotSetUp() {
    assertSame(FileStorage.disabled(),
        FileStorageBeans.create(StubFileStorageConfig.enabledIn(dir).withType(FileStorageConfig.Type.MINIO), CLOCK));
  }

  @Test
  void savesNothingForAnUnusableMinioUrl() {
    assertSame(FileStorage.disabled(), FileStorageBeans.create(
        StubFileStorageConfig.enabledInMinio("not a url", "gtfs", "key", "secret"), CLOCK));
  }

  /** Disabled storage still refuses what enabled storage would: the caller's mistake shows either way. */
  @Test
  void disabledStorageRefusesNamesThatCouldLeaveTheDirectory() {
    ApplicationException failure = assertThrows(ApplicationException.class,
        () -> FileStorage.disabled().save("../a.zip", CONTENT));

    assertEquals(ApplicationError.FILE_STORAGE_FILE_NAME_INVALID, failure.getError());
  }
}

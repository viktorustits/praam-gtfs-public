package ee.praamid.gtfs.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.logging.ApplicationException;
import ee.praamid.gtfs.logging.ApplicationError;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class FileStorageConfigValidatorTest {

  private static final Path DIR = Path.of("file-storage");

  @Test
  void acceptsAUsableConfiguration() {
    assertEquals(List.of(), FileStorageConfigValidator.problems(StubFileStorageConfig.enabledIn(DIR)));
  }

  /** Storage is optional: switched off, nothing else needs to be set, or right. */
  @Test
  void acceptsAnythingWhenDisabled() {
    StubFileStorageConfig config = StubFileStorageConfig.disabled().withDays(0).withMaxSize(0);

    assertEquals(List.of(), FileStorageConfigValidator.problems(config));
  }

  @Test
  void refusesLocalStorageWithoutADirectory() {
    assertProblem(StubFileStorageConfig.enabledIn(null), "file-storage.local.directory must be set");
  }

  /** Only the settings of the type in use matter: MinIO needs no directory. */
  @Test
  void acceptsAUsableMinioConfiguration() {
    assertEquals(List.of(), FileStorageConfigValidator.problems(minio("http://minio:9000", "gtfs", "key", "secret")));
  }

  @Test
  void refusesMinioWithoutItsSettings() {
    List<String> problems = FileStorageConfigValidator.problems(minio(null, " ", null, null));

    assertEquals(List.of(
        "file-storage.minio.url must be set when file-storage.type is minio",
        "file-storage.minio.bucket must be set when file-storage.type is minio",
        "file-storage.minio.access-key must be set when file-storage.type is minio",
        "file-storage.minio.secret-key must be set when file-storage.type is minio"), problems);
  }

  @Test
  void refusesLessThanADay() {
    assertProblem(StubFileStorageConfig.enabledIn(DIR).withDays(0), "file-storage.days must be at least 1");
  }

  @Test
  void refusesANonPositiveMaxSize() {
    assertProblem(StubFileStorageConfig.enabledIn(DIR).withMaxSize(0), "file-storage.max-size must be positive");
  }

  /** One failed start tells about every bad setting, not just the first. */
  @Test
  void reportsEveryProblemAtOnce() {
    StubFileStorageConfig config = StubFileStorageConfig.enabledIn(null).withDays(0).withMaxSize(0);

    ApplicationException failure = assertThrows(ApplicationException.class,
        () -> FileStorageConfigValidator.validate(config));

    assertEquals(ApplicationError.FILE_STORAGE_CONFIG_INVALID, failure.getError());

    assertTrue(failure.getMessage().contains("file-storage.local.directory"), failure.getMessage());
    assertTrue(failure.getMessage().contains("file-storage.days"), failure.getMessage());
    assertTrue(failure.getMessage().contains("file-storage.max-size"), failure.getMessage());
  }

  private static StubFileStorageConfig minio(String url, String bucket, String accessKey, String secretKey) {
    return StubFileStorageConfig.enabledInMinio(url, bucket, accessKey, secretKey);
  }

  private static void assertProblem(StubFileStorageConfig config, String expected) {
    List<String> problems = FileStorageConfigValidator.problems(config);

    assertEquals(1, problems.size(), problems.toString());
    assertTrue(problems.get(0).startsWith(expected), problems.get(0));
  }
}

package ee.praamid.gtfs.storage;

import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.logging.ApplicationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Checks the {@code file-storage.*} settings. {@link FileStorageBeans} runs it at startup, so a bad
 * value is reported straight away rather than on the first request or the first cleanup; storage
 * then turns itself off and the application starts without it.
 *
 * <p>With storage disabled the other settings are not used, so they are not checked; nor are those
 * of the type not in use.
 */
public final class FileStorageConfigValidator {

  private FileStorageConfigValidator() {
  }

  /**
   * @throws ApplicationException ({@link ApplicationError#FILE_STORAGE_CONFIG_INVALID}) naming every setting that is wrong, if any is
   */
  public static void validate(FileStorageConfig config) {
    List<String> problems = problems(config);
    if (!problems.isEmpty()) {
      throw ApplicationError.FILE_STORAGE_CONFIG_INVALID.withArgs(String.join("; ", problems));
    }
  }

  /** What is wrong with {@code config}, one entry per setting; empty when it is usable. */
  static List<String> problems(FileStorageConfig config) {
    List<String> problems = new ArrayList<>();
    if (!config.enabled()) {
      return problems;
    }
    if (config.days() < 1) {
      problems.add("file-storage.days must be at least 1, was " + config.days());
    }
    if (config.maxSize().asLongValue() < 1) {
      problems.add("file-storage.max-size must be positive, was " + config.maxSize().asLongValue());
    }
    switch (config.type()) {
      case LOCAL -> required(problems, config.local().directory(), "local.directory", "local");
      case MINIO -> {
        FileStorageConfig.Minio minio = config.minio();
        required(problems, minio.url(), "minio.url", "minio");
        required(problems, minio.bucket(), "minio.bucket", "minio");
        required(problems, minio.accessKey(), "minio.access-key", "minio");
        required(problems, minio.secretKey(), "minio.secret-key", "minio");
      }
    }
    return problems;
  }

  private static void required(List<String> problems, Optional<?> value, String setting, String type) {
    if (value.isEmpty() || value.get().toString().isBlank()) {
      problems.add("file-storage." + setting + " must be set when file-storage.type is " + type);
    }
  }
}

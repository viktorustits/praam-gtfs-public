package ee.praamid.gtfs.storage;

import io.quarkus.runtime.configuration.MemorySize;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

/** {@link FileStorageConfig} as plain values, for tests that build storage without Quarkus. */
public record StubFileStorageConfig(boolean enabled, Type type, int days, MemorySize maxSize,
    Duration cleanupInterval, Local local, Minio minio) implements FileStorageConfig {

  /** Kept locally in {@code directory} (none if {@code null}), for a day, with no size limit. */
  public static StubFileStorageConfig enabledIn(Path directory) {
    return new StubFileStorageConfig(true, Type.LOCAL, 1, bytes(Long.MAX_VALUE),
        Duration.ofMinutes(5), new StubLocal(Optional.ofNullable(directory)), StubMinio.NONE);
  }

  /** Kept in {@code bucket} on the MinIO at {@code url}, for a day, with no size limit. */
  public static StubFileStorageConfig enabledInMinio(String url, String bucket, String accessKey,
      String secretKey) {
    return new StubFileStorageConfig(true, Type.MINIO, 1, bytes(Long.MAX_VALUE),
        Duration.ofMinutes(5), new StubLocal(Optional.empty()),
        new StubMinio(Optional.ofNullable(url), Optional.ofNullable(bucket),
            Optional.ofNullable(accessKey), Optional.ofNullable(secretKey)));
  }

  public static StubFileStorageConfig disabled() {
    return new StubFileStorageConfig(false, Type.LOCAL, 1, bytes(Long.MAX_VALUE),
        Duration.ofMinutes(5), new StubLocal(Optional.empty()), StubMinio.NONE);
  }

  public StubFileStorageConfig withDays(int days) {
    return new StubFileStorageConfig(enabled, type, days, maxSize, cleanupInterval, local, minio);
  }

  public StubFileStorageConfig withMaxSize(long bytes) {
    return new StubFileStorageConfig(enabled, type, days, bytes(bytes), cleanupInterval, local, minio);
  }

  public StubFileStorageConfig withType(Type type) {
    return new StubFileStorageConfig(enabled, type, days, maxSize, cleanupInterval, local, minio);
  }

  private static MemorySize bytes(long bytes) {
    return MemorySize.of(bytes);
  }

  record StubLocal(Optional<Path> directory) implements Local {
  }

  record StubMinio(Optional<String> url, Optional<String> bucket, Optional<String> accessKey,
      Optional<String> secretKey) implements Minio {

    static final StubMinio NONE =
        new StubMinio(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
  }
}

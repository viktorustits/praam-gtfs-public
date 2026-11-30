package ee.praamid.gtfs.storage;

import io.quarkus.runtime.configuration.MemorySize;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

/**
 * The {@code file-storage.*} settings: whether copies of generated files are kept, where, and for
 * how long. All optional: with none of them set, nothing is saved. Only the settings of the
 * {@link #type()} in use need be set.
 */
@ConfigMapping(prefix = "file-storage")
public interface FileStorageConfig {

  /** Whether files are saved at all. Off unless turned on. */
  @WithDefault("false")
  boolean enabled();

  /** Where they are kept: {@code local} (the default) or {@code minio}. */
  @WithDefault("local")
  Type type();

  /**
   * How many days a saved file is kept, after it was last saved, before the cleanup deletes it. At
   * least 1. Over 1, the files are saved under a prefix (a subdirectory, locally) per UTC day,
   * named {@code yyyy-MM-dd}.
   */
  @WithDefault("1")
  int days();

  /**
   * The most the storage may hold, as a size such as {@code 2G} or {@code 500M}. Before each save,
   * the oldest files are deleted until the new one fits.
   */
  @WithDefault("2G")
  MemorySize maxSize();

  /**
   * How often the cleanup runs, as a duration such as {@code 5M} or {@code 1H}. Read by
   * {@code @Scheduled} on {@link FileStorageCleanup}; declared here so a bad value fails at startup.
   */
  @WithDefault("5M")
  Duration cleanupInterval();

  /** The {@code file-storage.local.*} settings, for {@link Type#LOCAL}. */
  Local local();

  /** The {@code file-storage.minio.*} settings, for {@link Type#MINIO}. */
  Minio minio();

  /** Where the copies are kept. */
  enum Type {
    /** Files in a directory: {@link LocalFileStorage}. */
    LOCAL,
    /** Objects in a MinIO, or other S3-compatible, bucket: {@link MinioFileStorage}. */
    MINIO
  }

  interface Local {

    /** The directory the files are saved in; created when missing. Required for {@code local}. */
    Optional<Path> directory();
  }

  /** All required for {@code minio}. */
  interface Minio {

    /** The server, such as {@code http://localhost:9000}. */
    Optional<String> url();

    /** The bucket the files are saved in; created when missing. */
    Optional<String> bucket();

    Optional<String> accessKey();

    /** Best given through the environment, as {@code FILE_STORAGE_MINIO_SECRET_KEY}. */
    Optional<String> secretKey();
  }
}

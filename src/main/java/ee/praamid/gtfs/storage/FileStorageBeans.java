package ee.praamid.gtfs.storage;

import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.logging.ApplicationException;
import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;
import org.jboss.logging.Logger;

/** Makes the {@link FileStorage} that {@code file-storage.*} asks for. */
@ApplicationScoped
public class FileStorageBeans {

  private static final Logger LOG = Logger.getLogger(FileStorageBeans.class);

  /**
   * The storage of {@code file-storage.type}, made at startup; {@link FileStorage#disabled()} if
   * {@code file-storage.enabled} is not true, or if the configuration fails
   * {@link FileStorageConfigValidator}. In that case the problems are logged as an error, but the
   * application starts all the same, without storage, since storage is only a trace.
   */
  @Produces
  @Singleton
  @Startup
  FileStorage fileStorage(FileStorageConfig config, Clock clock) {
    return create(config, clock);
  }

  /** What {@link #fileStorage} makes, outside the container. */
  static FileStorage create(FileStorageConfig config, Clock clock) {
    if (!config.enabled()) {
      LOG.info("File storage is disabled: generated files are not saved");
      return FileStorage.disabled();
    }
    try {
      FileStorageConfigValidator.validate(config);
      FileStorage storage = switch (config.type()) {
        case LOCAL -> new LocalFileStorage(config, clock);
        case MINIO -> new MinioFileStorage(config, clock);
      };
      LOG.infof("File storage is enabled: generated files are saved to %s", config.type());
      return storage;
    } catch (ApplicationException | IllegalArgumentException e) {
      // IllegalArgumentException: the MinIO client's, for a URL it cannot use
      LOG.errorf(e, ApplicationError.FILE_STORAGE_MISCONFIGURED.getMessage());
      return FileStorage.disabled();
    }
  }
}

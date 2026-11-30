package ee.praamid.gtfs.storage;

import java.util.Optional;

/**
 * Keeps a copy of generated files for {@code file-storage.days} days, so that a response the
 * application served can be looked at later. It is a trace, not a cache to answer from: nothing
 * saved is ever read back by the application.
 *
 * <p>Where the copies go is {@code file-storage.type}: a directory ({@link LocalFileStorage}) or a
 * MinIO bucket ({@link MinioFileStorage}). Both keep them the same way, described on
 * {@link AbstractFileStorage}. With storage disabled, or misconfigured, the bean is
 * {@link #disabled()}: see {@link FileStorageBeans}.
 */
public interface FileStorage {

  /**
   * Saves {@code content} under a new key made from {@code name}, unless it is the same as the last
   * content saved under that name. Never fails the caller: what cannot be saved is logged.
   *
   * @return the key it is kept under, relative to the storage's root and {@code /}-separated, or
   *     empty if storage is disabled or it could not be saved
   * @throws ee.praamid.gtfs.logging.ApplicationException
   *     {@link ee.praamid.gtfs.logging.ApplicationError#FILE_STORAGE_FILE_NAME_INVALID} if
   *     {@code name} is not a plain file name
   */
  Optional<String> save(String name, byte[] content);

  /** Deletes what is past the retention, and the oldest of the rest while over the size limit. */
  void cleanUp();

  /** Storage that saves nothing, for when it is turned off. */
  static FileStorage disabled() {
    return Disabled.INSTANCE;
  }

  /** What {@link #disabled()} returns. */
  enum Disabled implements FileStorage {
    INSTANCE;

    @Override
    public Optional<String> save(String name, byte[] content) {
      AbstractFileStorage.validateName(name);
      return Optional.empty();
    }

    @Override
    public void cleanUp() {
    }
  }
}

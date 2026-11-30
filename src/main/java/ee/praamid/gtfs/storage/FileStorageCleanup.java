package ee.praamid.gtfs.storage;

import io.quarkus.scheduler.Scheduled;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/**
 * Runs {@link FileStorage#cleanUp()} every {@code file-storage.cleanup-interval}, which catches
 * files expiring between saves. A run still going when the next is due is not overlapped; with
 * storage disabled, a run does nothing.
 *
 * <p>Its own bean because the storage is made by a producer ({@link FileStorageBeans}), and the
 * scheduler only finds {@code @Scheduled} methods on bean classes.
 */
@Singleton
public class FileStorageCleanup {

  @Inject
  FileStorage storage;

  @Scheduled(identity = "file-storage-cleanup", every = "${file-storage.cleanup-interval}",
      concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
  void cleanUp() {
    storage.cleanUp();
  }
}

package ee.praamid.gtfs.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.quarkus.scheduler.Scheduler;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** The cleanup is wired into the scheduler, on the schedule application.properties gives. */
@QuarkusTest
class FileStorageScheduleTest {

  @Inject
  Scheduler scheduler;
  @Inject
  FileStorageConfig config;

  @Test
  void schedulesTheCleanup() {
    assertNotNull(scheduler.getScheduledJob("file-storage-cleanup"),
        "no file-storage-cleanup job, scheduled were " + scheduler.getScheduledJobs());
  }

  @Test
  void capsTheStorageAtTwoGigabytes() {
    assertEquals(2L * 1024 * 1024 * 1024, config.maxSize().asLongValue());
  }

  @Test
  void runsTheCleanupEveryFiveMinutes() {
    assertEquals(Duration.ofMinutes(5), config.cleanupInterval());
  }
}

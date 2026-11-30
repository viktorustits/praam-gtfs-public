package ee.praamid.gtfs.storage;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.quarkus.scheduler.Scheduler;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

/** The cleanup is wired into the scheduler, on the schedule application.properties gives. */
@QuarkusTest
class FileStorageScheduleTest {

  @Inject
  Scheduler scheduler;

  @Test
  void schedulesTheCleanup() {
    assertNotNull(scheduler.getScheduledJob("file-storage-cleanup"),
        "no file-storage-cleanup job, scheduled were " + scheduler.getScheduledJobs());
  }
}

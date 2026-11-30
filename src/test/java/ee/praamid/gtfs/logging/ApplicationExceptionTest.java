package ee.praamid.gtfs.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class ApplicationExceptionTest {

  @Test
  void carriesItsError() {
    assertSame(ApplicationError.FILE_STORAGE_SAVE_FAILED,
        ApplicationError.FILE_STORAGE_SAVE_FAILED.withArgs("a.zip", "/data").getError());
  }

  @Test
  void fillsTheMessageInAfterTheCode() {
    ApplicationException exception =
        ApplicationError.FILE_STORAGE_SAVE_FAILED.withArgs("a.zip", "/data");

    assertEquals("[GTFS-102] Could not save a.zip to /data", exception.getMessage());
    assertNull(exception.getCause());
  }

  /** A trailing Throwable is the cause, and is not given to the message. */
  @Test
  void takesATrailingThrowableAsTheCause() {
    IOException cause = new IOException("disk full");

    ApplicationException exception =
        ApplicationError.FILE_STORAGE_SAVE_FAILED.withArgs("a.zip", "/data", cause);

    assertEquals("[GTFS-102] Could not save a.zip to /data", exception.getMessage());
    assertSame(cause, exception.getCause());
  }

  @Test
  void takesALoneThrowableAsTheCause() {
    IOException cause = new IOException("disk full");

    ApplicationException exception = ApplicationError.GTFS_ARCHIVE_WRITE_FAILED.withArgs(cause);

    assertEquals("[GTFS-301] Could not write the feed to an archive", exception.getMessage());
    assertSame(cause, exception.getCause());
  }

  /** A Throwable anywhere but last is just another argument to the message. */
  @Test
  void formatsAThrowableThatIsNotLast() {
    ApplicationException exception = ApplicationError.FILE_STORAGE_SAVE_FAILED
        .withArgs(new IOException("odd"), "/data");

    assertEquals("[GTFS-102] Could not save java.io.IOException: odd to /data",
        exception.getMessage());
    assertNull(exception.getCause());
  }
}

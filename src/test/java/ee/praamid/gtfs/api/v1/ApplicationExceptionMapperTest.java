package ee.praamid.gtfs.api.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import ee.praamid.gtfs.logging.ApplicationError;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.Test;

class ApplicationExceptionMapperTest {

  /** Not handled on its way to the API: a server error, naming its code but nothing else. */
  @Test
  void answersServerErrorWithTheCodeOnly() {
    Response response = new ApplicationExceptionMapper().toResponse(
        ApplicationError.GTFS_ARCHIVE_WRITE_FAILED.withArgs(new RuntimeException("disk full")));

    assertEquals(500, response.getStatus());
    assertEquals("[GTFS-301] Internal error", response.getEntity());
  }
}

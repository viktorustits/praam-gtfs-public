package ee.praamid.gtfs.api.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.logging.ApiError;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ApiExceptionMapperTest {

  private final ApiExceptionMapper mapper = new ApiExceptionMapper();

  @ParameterizedTest
  @EnumSource(ApiError.class)
  void answersWithTheStatusOfTheError(ApiError error) {
    Response response = mapper.toResponse(error.withArgs("a", "b"));

    assertEquals(error.getStatus(), response.getStatus());
  }

  /** Upstream's fault, and worth retrying: a internal server error, saying what went wrong. */
  @Test
  void answersAnUnavailableSourceWithInternalServerError() {
    Response response = mapper.toResponse(ApiError.FEED_SOURCE_UNAVAILABLE.withArgs(
        "connection refused", new RuntimeException("connection refused")));

    assertEquals(500, response.getStatus());
    assertTrue(response.getEntity().toString().contains("connection refused"),
        response.getEntity().toString());
  }

  /** The caller's mistake: a client error, saying what to fix. */
  @Test
  void answersABackwardsRangeWithBadRequestAndTheReason() {
    Response response = mapper.toResponse(
        ApiError.FEED_DATE_RANGE_INVALID.withArgs("2026-01-01", "2026-01-02"));

    assertEquals(400, response.getStatus());
    assertEquals("[GTFS-002] dateTo 2026-01-01 is before dateFrom 2026-01-02", response.getEntity());
  }
}

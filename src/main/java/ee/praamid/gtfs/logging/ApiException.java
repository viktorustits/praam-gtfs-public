package ee.praamid.gtfs.logging;

import lombok.Getter;

/**
 * An {@link ApiError} thrown: made by {@link ApiError#withArgs}, it is answered with the error's
 * HTTP status, and its message, the error's code and message filled in with the arguments, such as
 * {@code [GTFS-002] dateTo 2026-01-01 is before dateFrom 2026-01-02}.
 */
@Getter
public class ApiException extends RuntimeException {

  private final ApiError error;

  ApiException(ApiError error, Object... args) {
    super(ApplicationException.message(error.getCode(), error.getMessage(), args),
        ApplicationException.cause(args));
    this.error = error;
  }
}

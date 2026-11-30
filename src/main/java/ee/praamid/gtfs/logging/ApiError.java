package ee.praamid.gtfs.logging;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * The errors that answer a request: each with the HTTP status it is answered with, besides a code
 * and message as {@link ApplicationError} has. Its codes are from the same range as
 * {@link ApplicationError}'s, and never the same as one of them.
 *
 * <p>Thrown only where the error is the request's answer; an error that is handled before it gets
 * that far is an {@link ApplicationError}.
 */
@Getter
@RequiredArgsConstructor
public enum ApiError {

  FEED_DATE_RANGE_INVALID("GTFS-002", 400, "dateTo %s is before dateFrom %s"),
  FEED_SOURCE_UNAVAILABLE("GTFS-003", 500, "The timetable source is unavailable: %s"),
  FEED_SOURCE_DATA_INVALID("GTFS-004", 500, "The timetable source sent data that cannot be published: %s");

  /** Stable across rewording: what logs are searched and alerted on by. */
  private final String code;
  /** The HTTP status the request is answered with. */
  private final int status;
  /** A printf format, filled in with the arguments given where it is thrown. */
  private final String message;

  /**
   * This error as an exception to throw, its message filled in with {@code args}. A
   * {@link Throwable} as the last argument is the cause, not one of the arguments to the message:
   * {@code throw FEED_SOURCE_UNAVAILABLE.withArgs(e.getMessage(), e)}.
   */
  public ApiException withArgs(Object... args) {
    return new ApiException(this, args);
  }
}

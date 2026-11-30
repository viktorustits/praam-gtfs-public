package ee.praamid.gtfs.logging;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Every error the application throws or logs, but for those a request is answered with (see
 * {@link ApiError}), each with a stable code to search and alert on.
 *
 * <p>{@link #getMessage()} is a printf format ({@code %s}, {@code %d}), filled in with the
 * arguments given where it is thrown or logged. The code stays the same when the message is
 * reworded, so a constant may be renamed or reworded, but its code is never reused for something
 * else.
 */
@Getter
@RequiredArgsConstructor
public enum ApplicationError {

  // API: the errors a request is answered with are ApiError's, GTFS-002 to GTFS-004
  API_ERROR_ANSWERED("GTFS-001", "Answered the request with %d"),
  UNHANDLED_ERROR("GTFS-005", "Unhandled error, answered with 500"),

  // File storage
  FILE_STORAGE_MISCONFIGURED("GTFS-101", "File storage is enabled but misconfigured, so it is turned off"),
  FILE_STORAGE_SAVE_FAILED("GTFS-102", "Could not save %s to %s"),
  FILE_STORAGE_TOUCH_FAILED("GTFS-103", "Could not touch %s in %s, saving it again"),
  FILE_STORAGE_LIST_FAILED("GTFS-104", "Could not list %s"),
  FILE_STORAGE_DELETE_FAILED("GTFS-105", "Could not delete %s from %s"),
  FILE_STORAGE_DIRECTORY_DELETE_FAILED("GTFS-106", "Could not delete directory %s"),
  FILE_STORAGE_CLEANUP_FAILED("GTFS-107", "Could not clean up %s"),
  FILE_STORAGE_OVER_LIMIT("GTFS-108", "%s goes over its %d byte limit, with %d bytes left that may"
      + " not be deleted and %d more being saved"),
  FILE_STORAGE_WRITE_FAILED("GTFS-109", "Could not write %s to %s"),
  FILE_STORAGE_OBJECT_TOUCH_FAILED("GTFS-110", "Could not touch %s in %s"),
  FILE_STORAGE_CONFIG_INVALID("GTFS-111", "Invalid file storage configuration: %s"),
  FILE_STORAGE_FILE_NAME_INVALID("GTFS-112", "Not a valid file name: %s"),
  FILE_STORAGE_SHA256_UNAVAILABLE("GTFS-113", "SHA-256 is not available, though every Java platform has it"),

  // Data sources
  DATA_SOURCE_UNAVAILABLE("GTFS-201", "%s did not answer: %s"),
  PRAAMID_DIRECTION_PORT_MISSING("GTFS-202", "Direction %s has no %s to get at"),
  PRAAMID_EVENT_TIME_MISSING("GTFS-203", "Event %s has no %s, so there is no time to publish for it"),
  PRAAMID_EVENT_ARRIVES_BEFORE_DEPARTURE("GTFS-204", "Event %s arrives at %s, before it departs at %s"),
  PRAAMID_EVENTS_TRUNCATED("GTFS-205", "Direction %s has %d events on %s but the API answered only %d,"
      + " and a single day cannot be split any further"),
  PRAAMID_EVENTS_RANGE_HALVED("GTFS-206", "Direction %s has %d events from %s to %s but the API answered"
      + " only %d, so the range is asked for again in halves: its days per request may be set too high"),

  // GTFS archive
  GTFS_ARCHIVE_WRITE_FAILED("GTFS-301", "Could not write the feed to an archive");

  /** Stable across rewording: what logs are searched and alerted on by. */
  private final String code;
  /** A printf format, filled in with the arguments given where it is thrown or logged. */
  private final String message;

  /**
   * This error as an exception to throw, its message filled in with {@code args}. A
   * {@link Throwable} as the last argument is the cause, not one of the arguments to the message:
   * {@code throw FILE_STORAGE_WRITE_FAILED.withArgs(key, location(), e)}.
   */
  public ApplicationException withArgs(Object... args) {
    return new ApplicationException(this, args);
  }
}

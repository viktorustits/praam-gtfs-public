package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import ee.praamid.gtfs.logging.ApplicationError;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/**
 * Reads the times of an event of the API on the agency's clock, failing on a missing one rather
 * than silently dropping the crossing.
 */
final class EventTimeUtil {

  private EventTimeUtil() {
  }

  /**
   * The day the event belongs to, which is the day it departs on the operator's clock. A crossing
   * that lands after midnight still runs on the day it left.
   */
  static LocalDate departureDate(Event event, ZoneId zone) {
    return departure(event, zone).toLocalDate();
  }

  static LocalDateTime departure(Event event, ZoneId zone) {
    return localTime(event, event.getDtstart(), "dtstart", zone);
  }

  static LocalDateTime arrival(Event event, ZoneId zone) {
    return localTime(event, event.getDtend(), "dtend", zone);
  }

  private static LocalDateTime localTime(Event event, Date instant, String field, ZoneId zone) {
    if (instant == null) {
      throw ApplicationError.PRAAMID_EVENT_TIME_MISSING.withArgs(event.getUid(), field);
    }
    return instant.toInstant().atZone(zone).toLocalDateTime();
  }
}

package ee.praamid.gtfs.datasource.v1;

import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.logging.ApplicationException;
import java.time.LocalDate;
import java.time.ZoneId;
import org.onebusaway.gtfs.services.GtfsMutableDao;

/**
 * Where the timetable comes from, and the one thing a new source has to implement.
 *
 * <p>A source publishes for exactly one agency. How it fetches and how it converts is its own
 * business; the feed only asks it for the GTFS of a range of days.
 */
public interface DataSource {

  /**
   * The clock the timetable is published against, known before anything is loaded so that the
   * caller can tell which day it is for the agency.
   */
  ZoneId getTimezone();

  /**
   * The GTFS feed of the departure dates {@code dateFrom} to {@code dateTo}, both inclusive.
   *
   * <p>The timetable only: describing the feed itself ({@code feed_info.txt}) is the publishing
   * application's business, which adds it to the feed handed back, so the feed has to take it.
   *
   * @throws ApplicationException {@link ApplicationError#DATA_SOURCE_UNAVAILABLE} if the source
   *                               cannot be reached or refuses the request; another error if what
   *                               the source answers cannot be made into a feed
   * @throws IllegalArgumentException if what the source answers cannot be made into a feed, as
   *                                  found by a library the source converts with
   */
  GtfsMutableDao load(LocalDate dateFrom, LocalDate dateTo);
}

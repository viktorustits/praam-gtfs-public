package ee.praamid.gtfs.businesslogic.v1;

import ee.praamid.gtfs.storage.FileStorage;
import ee.praamid.gtfs.datasource.v1.DataSource;
import ee.praamid.gtfs.gtfs.archive.GtfsArchive;
import ee.praamid.gtfs.logging.ApiError;
import ee.praamid.gtfs.logging.ApiException;
import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.logging.ApplicationException;
import io.quarkus.cache.CacheResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;
import org.onebusaway.gtfs.services.GtfsDao;
import org.onebusaway.gtfs.services.GtfsMutableDao;

/**
 * Builds the GTFS feed of the timetable: decides which days it covers, and has the
 * {@link DataSource} make the feed of those days.
 *
 * <p>Nothing here knows what the source's API answers or how it becomes GTFS: that is the source's
 * business. What is left here is the window, describing the feed as this application's
 * ({@code feed_info.txt}), and telling an unusable source apart from a bad request.
 */
@ApplicationScoped
public class GtfsFeedService {

  /** The Quarkus cache of built archives; its expiry is {@code feed.cache-duration}. */
  static final String ARCHIVE_CACHE = "feed-archive";

  @Inject
  DataSource source;
  @Inject
  Clock clock;
  @Inject
  FeedConfig config;
  @Inject
  FeedPublisherConfig publisher;
  @Inject
  FileStorage fileStorage;

  /**
   * The current feed as the zip archive consumers fetch.
   *
   * <p>Served from the cache when one was built for the same window less than
   * {@code feed.cache-duration} ago, with no work done at all; built afresh otherwise. When file
   * storage is enabled, a copy of each archive built is saved to the {@link FileStorage},
   * named after the window it covers, so that a response can be traced later; it is never served
   * from there. An archive the same as the last one saved is not saved again. A feed that cannot
   * be built is neither saved nor cached.
   *
   * @see #buildCurrentFeed()
   */
  public byte[] currentArchive() {
    LocalDate today = today();
    return archive(today, today.plusDays(config.days()));
  }

  /**
   * The archive of {@code dateFrom} to {@code dateTo}, built and saved for tracing, then cached by
   * Quarkus under those dates for {@code feed.cache-duration}. A call within that time gets the
   * cached bytes and nothing here runs: the source is not asked and nothing is saved. A new day is
   * a new window, so it is never answered from the day before. A failure is not cached.
   *
   * <p>Package-private rather than private, since Quarkus does not intercept private methods.
   */
  @CacheResult(cacheName = ARCHIVE_CACHE)
  byte[] archive(LocalDate dateFrom, LocalDate dateTo) {
    byte[] archive = GtfsArchive.toZipBytes(buildFeed(dateFrom, dateTo));
    fileStorage.save(archiveName(dateFrom, dateTo), archive);
    return archive;
  }


  /**
   * The feed for today and the {@code feed.days} days after it, both ends inclusive.
   *
   * <p>Today is today on the source's clock, not on whatever machine happens to build the feed:
   * the timetable is published against that clock, so the window has to start from it too.
   */
  public GtfsDao buildCurrentFeed() {
    LocalDate today = today();
    return buildFeed(today, today.plusDays(config.days()));
  }

  /** The name the archive of {@code dateFrom} to {@code dateTo} is saved under, before its timestamp. */
  static String archiveName(LocalDate dateFrom, LocalDate dateTo) {
    return "gtfs_" + dateFrom + "_" + dateTo + ".zip";
  }

  private LocalDate today() {
    return LocalDate.now(clock.withZone(source.getTimezone()));
  }

  /**
   * The feed for the departure dates {@code dateFrom} to {@code dateTo}, both inclusive: every
   * route the source has, and the trips that depart on those days, described as published by this
   * application ({@link FeedInfoFactory}).
   *
   * @param dateFrom the first departure date of the feed
   * @param dateTo   the last departure date of the feed, not before {@code dateFrom}
   * @return the feed, ready for the library to write
   * @throws ApiException {@link ApiError#FEED_DATE_RANGE_INVALID} if {@code dateTo} is before
   *                       {@code dateFrom}; {@link ApiError#FEED_SOURCE_UNAVAILABLE} if the source
   *                       cannot be reached; {@link ApiError#FEED_SOURCE_DATA_INVALID} if what it
   *                       answers cannot be made into a feed
   */
  public GtfsDao buildFeed(LocalDate dateFrom, LocalDate dateTo) {
    validateRange(dateFrom, dateTo);
    GtfsMutableDao feed = load(dateFrom, dateTo);
    feed.saveEntity(FeedInfoFactory.feedInfo(publisher, feed, dateFrom, dateTo));
    return feed;
  }

  /** The source's timetable of the range, its failures told apart as {@link #buildFeed} says. */
  private GtfsMutableDao load(LocalDate dateFrom, LocalDate dateTo) {
    try {
      return source.load(dateFrom, dateTo);
    } catch (ApplicationException e) {
      if (e.getError() == ApplicationError.DATA_SOURCE_UNAVAILABLE) {
        throw ApiError.FEED_SOURCE_UNAVAILABLE.withArgs(e.getMessage(), e);
      }
      // The range was checked above, so this is the source's data failing its conversion.
      throw ApiError.FEED_SOURCE_DATA_INVALID.withArgs(e.getMessage(), e);
    } catch (IllegalArgumentException e) {
      throw ApiError.FEED_SOURCE_DATA_INVALID.withArgs(e.getMessage(), e);
    }
  }

  private static void validateRange(LocalDate dateFrom, LocalDate dateTo) {
    Objects.requireNonNull(dateFrom, "dateFrom");
    Objects.requireNonNull(dateTo, "dateTo");
    if (dateTo.isBefore(dateFrom)) {
      throw ApiError.FEED_DATE_RANGE_INVALID.withArgs(dateTo, dateFrom);
    }
  }
}

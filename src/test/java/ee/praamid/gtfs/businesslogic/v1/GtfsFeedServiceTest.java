package ee.praamid.gtfs.businesslogic.v1;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.storage.FileStorage;
import ee.praamid.gtfs.datasource.v1.DataSource;
import ee.praamid.gtfs.logging.ApiError;
import ee.praamid.gtfs.logging.ApiException;
import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.logging.ApplicationException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.onebusaway.gtfs.impl.GtfsDaoImpl;
import org.onebusaway.gtfs.model.FeedInfo;
import org.onebusaway.gtfs.services.GtfsDao;
import org.onebusaway.gtfs.services.GtfsMutableDao;

/**
 * The service on its own: a fixed clock, a data source that answers with a feed from memory, and
 * a storage that only notes what it was handed. How a source makes its feed, and how a storage
 * keeps its copies, are theirs to test.
 */
class GtfsFeedServiceTest {

  /** 22:30 UTC on 30 August is already 01:30 on 31 August in Tallinn. */
  private static final Clock LATE_EVENING_UTC =
      Clock.fixed(Instant.parse("2026-08-30T22:30:00Z"), ZoneOffset.UTC);

  private static final LocalDate DAY = LocalDate.of(2026, 8, 31);

  private final RecordingStorage storage = new RecordingStorage();

  /** The source makes the timetable; the service describes the feed as this application's. */
  @Test
  void describesTheFeedAsPublishedByThisApplicationForTheWindowBuilt() {
    GtfsDao feed = service(new FakeDataSource(), 2).buildFeed(DAY, DAY.plusDays(2));

    assertEquals(1, feed.getAllFeedInfos().size());
    FeedInfo info = feed.getAllFeedInfos().iterator().next();
    assertEquals(StubFeedPublisherConfig.NAME, info.getPublisherName());
    assertEquals(StubFeedPublisherConfig.URL, info.getPublisherUrl());
    assertTrue(info.getVersion().startsWith("20260831-20260902-"), info.getVersion());
  }

  @Test
  void startsTheCurrentFeedOnTodayOnTheAgencysClock() {
    FakeDataSource source = new FakeDataSource();

    service(source, 2).currentArchive();

    assertEquals(List.of(List.of(DAY, DAY.plusDays(2))), source.loads);
  }

  @Test
  void loadsTheRangeItBuilds() {
    FakeDataSource source = new FakeDataSource();

    service(source, 0).buildFeed(DAY, DAY.plusDays(2));

    assertEquals(List.of(List.of(DAY, DAY.plusDays(2))), source.loads);
  }

  /** The feed is the source's, as it is: nothing is added, dropped or rebuilt on the way. */
  @Test
  void publishesTheFeedTheSourceMade() {
    FakeDataSource source = new FakeDataSource();

    assertSame(source.feed, service(source, 0).buildFeed(DAY, DAY));
  }

  @Test
  void reportsAnUnavailableSourceAsAnUnavailableFeed() {
    ApplicationException outage = ApplicationError.DATA_SOURCE_UNAVAILABLE
        .withArgs("The source", "connection refused", new RuntimeException("connection refused"));
    FakeDataSource down = new FakeDataSource();
    down.failure = outage;

    ApiException failure =
        assertThrows(ApiException.class, () -> service(down, 0).currentArchive());

    assertEquals(ApiError.FEED_SOURCE_UNAVAILABLE, failure.getError());
    assertSame(outage, failure.getCause());
  }

  /** The source failing to convert what it fetched is as unpublishable as the source being down. */
  @Test
  void reportsUnpublishableSourceDataAsInvalidSourceData() {
    FakeDataSource broken = new FakeDataSource();
    broken.failure = ApplicationError.PRAAMID_EVENT_TIME_MISSING.withArgs("RH-1", "dtstart");

    ApiException failure =
        assertThrows(ApiException.class, () -> service(broken, 0).currentArchive());

    assertEquals(ApiError.FEED_SOURCE_DATA_INVALID, failure.getError());
    assertSame(broken.failure, failure.getCause());
  }

  /** A library the source converts with may refuse the data too, with an exception of its own. */
  @Test
  void reportsDataALibraryRefusesAsInvalidSourceData() {
    FakeDataSource broken = new FakeDataSource();
    broken.failure = new IllegalArgumentException("a sailing with no times");

    ApiException failure =
        assertThrows(ApiException.class, () -> service(broken, 0).currentArchive());

    assertEquals(ApiError.FEED_SOURCE_DATA_INVALID, failure.getError());
  }

  /** A copy for tracing, named after the window it covers: the storage adds when it was saved. */
  @Test
  void savesACopyOfTheCurrentArchiveForTracing() {
    byte[] archive = service(new FakeDataSource(), 2).currentArchive();

    assertEquals(List.of("gtfs_2026-08-31_2026-09-02.zip"), storage.names);
    assertArrayEquals(archive, storage.contents.get(0));
  }

  /**
   * Outside Quarkus there is no cache: every request builds the feed again, the same feed giving
   * the same archive, and hands it to the storage, whose business it is not to keep it twice.
   */
  @Test
  void buildsAndSavesTheCurrentArchiveOnEveryRequestOutsideTheCache() {
    FakeDataSource source = new FakeDataSource();
    GtfsFeedService service = service(source, 2);

    byte[] first = service.currentArchive();
    byte[] second = service.currentArchive();

    assertEquals(2, source.loads.size());
    assertArrayEquals(first, second);
    assertEquals(2, storage.names.size());
  }

  /** Storage is optional: with it off, the archive is served all the same. */
  @Test
  void servesTheCurrentArchiveWithStorageDisabled() {
    GtfsFeedService service = service(new FakeDataSource(), 2);
    service.fileStorage = FileStorage.disabled();

    assertTrue(service.currentArchive().length > 0);
  }

  @Test
  void savesNothingWhenTheSourceIsDown() {
    FakeDataSource source = new FakeDataSource();
    source.failure = ApplicationError.DATA_SOURCE_UNAVAILABLE.withArgs("The source", "refused");

    ApiException failure =
        assertThrows(ApiException.class, () -> service(source, 0).currentArchive());
    assertEquals(ApiError.FEED_SOURCE_UNAVAILABLE, failure.getError());
    assertEquals(List.of(), storage.names);
  }

  /** A backwards range is the caller's mistake, not the source's: reported as such, nothing loaded. */
  @Test
  void refusesARangeThatEndsBeforeItStarts() {
    FakeDataSource source = new FakeDataSource();
    GtfsFeedService service = service(source, 0);

    ApiException failure =
        assertThrows(ApiException.class, () -> service.buildFeed(DAY, DAY.minusDays(1)));

    assertEquals(ApiError.FEED_DATE_RANGE_INVALID, failure.getError());
    assertEquals(List.of(), source.loads);
  }

  private GtfsFeedService service(DataSource source, int days) {
    GtfsFeedService service = new GtfsFeedService();
    service.source = source;
    service.clock = LATE_EVENING_UTC;
    service.config = new StubFeedConfig(days, Duration.ZERO);
    service.publisher = StubFeedPublisherConfig.withoutContact();
    service.fileStorage = storage;
    return service;
  }

  /** Notes every file it is handed, and keeps nothing. */
  private static class RecordingStorage implements FileStorage {

    final List<String> names = new ArrayList<>();
    final List<byte[]> contents = new ArrayList<>();

    @Override
    public Optional<String> save(String name, byte[] content) {
      names.add(name);
      contents.add(content);
      return Optional.of(name);
    }

    @Override
    public void cleanUp() {
    }
  }

  /** A source on Tallinn's clock, answering with the same feed and remembering what it loaded. */
  private static class FakeDataSource implements DataSource {

    final GtfsMutableDao feed = new GtfsDaoImpl();
    final List<List<LocalDate>> loads = new ArrayList<>();
    RuntimeException failure;

    @Override
    public ZoneId getTimezone() {
      return ZoneId.of("Europe/Tallinn");
    }

    @Override
    public GtfsMutableDao load(LocalDate dateFrom, LocalDate dateTo) {
      loads.add(List.of(dateFrom, dateTo));
      if (failure != null) {
        throw failure;
      }
      return feed;
    }
  }
}

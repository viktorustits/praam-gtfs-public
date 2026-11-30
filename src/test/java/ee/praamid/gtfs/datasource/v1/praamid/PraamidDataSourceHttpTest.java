package ee.praamid.gtfs.datasource.v1.praamid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ee.praamid.gtfs.datasource.v1.praamid.client.PraamidClientConfig;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.logging.ApplicationException;
import io.quarkus.cache.Cache;
import io.quarkus.cache.CacheName;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * The source asking {@link MockPraamidApi} over real HTTP, through the application's own client:
 * the requests it sends, and the answers it reads. What it does with them is
 * {@link PraamidDataSourceTest}'s.
 */
@QuarkusTest
@WithTestResource(MockPraamidApi.class)
class PraamidDataSourceHttpTest {

  private static final LocalDate FROM = LocalDate.of(2026, 11, 12);
  private static final LocalDate TO = LocalDate.of(2026, 12, 12);

  @Inject
  PraamidDataSource source;
  @Inject
  @CacheName(PraamidClientConfig.PREFIX + "-events")
  Cache eventsCache;
  @Inject
  @CacheName(PraamidClientConfig.PREFIX + "-directions")
  Cache directionsCache;

  /**
   * The sailings of every time of every day of the dates asked for: what the feed publishes is
   * decided by the query sent, not by whatever the API does with a parameter left out.
   */
  @Test
  void asksForTheSailingsOfEveryTimeAndWeekday() {
    eventsCache.invalidateAll().await().indefinitely();
    MockPraamidApi.clearRequests();
    LocalDate day = LocalDate.of(2026, 11, 13);

    source.getEvents(direction("HR"), day, day);

    assertEquals(List.of(Map.of("direction", "HR",
            "departure-date-from", "2026-11-13", "departure-date-to", "2026-11-13",
            "time-from", "0", "time-to", "2400",
            "weekdays", "1,2,3,4,5,6,7")),
        MockPraamidApi.eventQueries());
  }

  /**
   * The same query again is answered from the client's cache, not asked of the API: equal queries
   * have to be equal objects for the cache to tell.
   */
  @Test
  void asksTheApiOnceForARepeatedQuery() {
    eventsCache.invalidateAll().await().indefinitely();
    MockPraamidApi.clearRequests();
    LocalDate day = LocalDate.of(2026, 11, 13);

    source.getEvents(direction("HR"), day, day);
    source.getEvents(direction("HR"), day, day);

    assertEquals(1, MockPraamidApi.eventQueries().size());
  }

  /**
   * praamid.ee answers with about 10 KB of headers, more than the client's default limit of 8 KB:
   * without {@code ClientBuilderListener} raising it, every call fails.
   */
  @Test
  void readsAnAnswerWithMoreHeadersThanTheClientAcceptsByDefault() {
    directionsCache.invalidateAll().await().indefinitely();

    assertEquals(4, source.getDirections().size());
  }

  /**
   * The dates asked for reach the API: the mock answers only the recorded sailings departing in
   * them, 8 + 6 + 7 for HR from 13 to 15 November.
   */
  @Test
  void readsOnlyTheEventsOfTheDatesAskedFor() {
    List<Event> events = source.getEvents(direction("HR"),
        LocalDate.of(2026, 11, 13), LocalDate.of(2026, 11, 15));

    assertEquals(21, events.size());
  }

  @Test
  void readsEveryRecordedDirectionWithItsPorts() {
    Map<String, String> portsByDirection = source.getDirections().stream().collect(
        Collectors.toMap(Direction::getCode,
            direction -> direction.getFromPort().getCode() + direction.getToPort().getCode()));

    assertEquals(Map.of("VK", "VK", "KV", "KV", "RH", "RH", "HR", "HR"), portsByDirection);
  }

  /** The direction is sent as a query parameter: the mock answers with that direction's events. */
  @Test
  void readsTheEventsOfTheDirectionAskedFor() {
    List<Event> events = source.getEvents(direction("HR"), FROM, TO);

    assertEquals(100, events.size());
    assertEquals("1011961842687330107644655157666328720739", events.get(0).getUid(),
        "the first sailing recorded for HR");
  }

  /** An error answer from the API is an outage, not a bug of ours. */
  @Test
  void reportsAnErrorAnswerAsUnavailable() {
    ApplicationException failure = assertThrows(ApplicationException.class,
        () -> source.getEvents(direction("UNKNOWN"), FROM, TO));

    assertEquals(ApplicationError.DATA_SOURCE_UNAVAILABLE, failure.getError());
  }

  @Test
  void readsAnAnswerWithNoListAsEmpty() {
    assertEquals(List.of(), source.getEvents(direction("EMPTY"), FROM, TO));
  }

  /** A direction to ask the events of: only its code is sent. */
  private static Direction direction(String code) {
    return PraamidData.direction(code, null, null, null);
  }
}

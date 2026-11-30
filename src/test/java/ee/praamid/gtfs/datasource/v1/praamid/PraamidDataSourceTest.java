package ee.praamid.gtfs.datasource.v1.praamid;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.logging.ApplicationException;
import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.datasource.v1.praamid.client.PraamidClientConfig;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Port;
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
import org.junit.jupiter.api.function.Executable;

/**
 * The source asking {@link MockPraamidApi} over real HTTP, through the application's own client.
 */
@QuarkusTest
@WithTestResource(MockPraamidApi.class)
class PraamidDataSourceTest {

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
    MockPraamidApi.clearEventQueries();
    LocalDate day = LocalDate.of(2026, 11, 13);

    source.getEvents(direction("HR"), day, day);

    assertEquals(List.of(Map.of("direction", "HR",
            "departure-date-from", "2026-11-13", "departure-date-to", "2026-11-13",
            "time-from", "0", "time-to", "2400",
            "weekdays", "1,2,3,4,5,6,7")),
        MockPraamidApi.eventQueries());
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

  @Test
  void acceptsADirectionBetweenTwoPorts() {
    assertDoesNotThrow(() -> PraamidDataSource.validatePorts(direction("RH", port("R"), port("H"))));
  }

  /** A crossing that does not say where it leaves from has no first call to make. */
  @Test
  void refusesADirectionWithNoFromPort() {
    ApplicationException failure = assertThrows(ApplicationException.class,
        () -> PraamidDataSource.validatePorts(direction("RH", null, port("H"))));

    assertEquals(ApplicationError.PRAAMID_DIRECTION_PORT_MISSING, failure.getError());

    assertTrue(failure.getMessage().contains("RH"), failure.getMessage());
    assertTrue(failure.getMessage().contains("fromPort"), failure.getMessage());
  }

  @Test
  void refusesADirectionWithNoToPort() {
    assertPortMissing(
        () -> PraamidDataSource.validatePorts(direction("RH", port("R"), null)));
  }

  /** A port with no code cannot be told apart from any other, so it cannot be a stop. */
  @Test
  void refusesAPortWithABlankCode() {
    assertPortMissing(
        () -> PraamidDataSource.validatePorts(direction("RH", port("R"), port(" "))));
  }

  private static void assertPortMissing(Executable validation) {
    assertEquals(ApplicationError.PRAAMID_DIRECTION_PORT_MISSING,
        assertThrows(ApplicationException.class, validation).getError());
  }

  private static Direction direction(String code) {
    return direction(code, null, null);
  }

  private static Direction direction(String code, Port from, Port to) {
    Direction direction = new Direction();
    direction.setCode(code);
    direction.setFromPort(from);
    direction.setToPort(to);
    return direction;
  }

  private static Port port(String code) {
    Port port = new Port();
    port.setCode(code);
    return port;
  }
}

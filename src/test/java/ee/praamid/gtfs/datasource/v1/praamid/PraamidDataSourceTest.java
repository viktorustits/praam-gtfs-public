package ee.praamid.gtfs.datasource.v1.praamid;

import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.direction;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.event;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.port;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.datasource.v1.praamid.EventQueryRangeUtil.DateRange;
import ee.praamid.gtfs.logging.ApplicationException;
import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.datasource.v1.praamid.client.PraamidOnlineClient;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import ee.praamid.gtfs.datasource.v1.praamid.dto.EventQueryParams;
import ee.praamid.gtfs.datasource.v1.praamid.dto.ListResponse;
import jakarta.ws.rs.ProcessingException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.onebusaway.gtfs.services.GtfsDao;

/**
 * {@link PraamidDataSource} on its own, over a client that answers from memory. Over real HTTP:
 * {@link PraamidDataSourceHttpTest}.
 */
class PraamidDataSourceTest {

  private static final LocalDate FROM = LocalDate.of(2026, 8, 31);
  private static final LocalDate TO = LocalDate.of(2026, 9, 2);

  private static final Direction ROHUKULA_HELTERMAA =
      direction("RH", "Rohuküla-Heltermaa", port("R", "Rohuküla"), port("H", "Heltermaa"));
  private static final Direction HELTERMAA_ROHUKULA =
      direction("HR", "Heltermaa-Rohuküla", port("H", "Heltermaa"), port("R", "Rohuküla"));
  private static final Direction VIRTSU_KUIVASTU =
      direction("VK", "Virtsu-Kuivastu", port("V", "Virtsu"), port("K", "Kuivastu"));

  /** Everything is fetched up front: the directions once, and each direction's events once. */
  @Test
  void asksForTheDirectionsOnceAndForEachDirectionsEventsOnce() {
    FakeClient client = new FakeClient(ROHUKULA_HELTERMAA, HELTERMAA_ROHUKULA);

    fetch(client);

    assertEquals(1, client.directionRequests);
    assertEquals(List.of("RH", "HR"),
        client.eventRequests.stream().map(EventQueryParams::getDirection).toList());
  }

  @Test
  void asksForTheEventsOfTheRangeItLoads() {
    FakeClient client = new FakeClient(ROHUKULA_HELTERMAA);

    fetch(client);

    EventQueryParams params = client.eventRequests.get(0);
    assertEquals(FROM, params.getDateFrom());
    assertEquals(TO, params.getDateTo());
  }

  /** What the API answered is handed out as it is, each direction with its own sailings. */
  @Test
  void handsOutEveryDirectionWithItsSailingsAndTheRangeLoaded() {
    Event sailing = event("RH-0730", FROM, LocalTime.of(7, 30), LocalTime.of(8, 5));
    FakeClient client = new FakeClient(ROHUKULA_HELTERMAA, HELTERMAA_ROHUKULA);
    client.events.put("RH", List.of(sailing));

    PraamidDataSourceData data = fetch(client);

    assertEquals(FROM, data.dateFrom());
    assertEquals(TO, data.dateTo());
    assertEquals(List.of(ROHUKULA_HELTERMAA, HELTERMAA_ROHUKULA),
        List.copyOf(data.eventsByDirection().keySet()));
    assertEquals(List.of(sailing), data.eventsByDirection().get(ROHUKULA_HELTERMAA));
    assertEquals(List.of(), data.eventsByDirection().get(HELTERMAA_ROHUKULA));
  }

  /** A load is what was fetched, converted: the feed has a trip for the sailing the API answered. */
  @Test
  void loadsTheFeedOfWhatItFetched() {
    FakeClient client = new FakeClient(ROHUKULA_HELTERMAA);
    client.events.put("RH", List.of(event("RH-0730", FROM, LocalTime.of(7, 30), LocalTime.of(8, 5))));

    GtfsDao feed = source(client).load(FROM, TO);

    assertEquals(List.of("RH-0730"),
        feed.getAllTrips().stream().map(trip -> trip.getId().getId()).toList());
    assertEquals(2, feed.getAllStops().size());
  }

  /** The clock is known before loading. */
  @Test
  void tellsTheTimezoneOfItsAgencyWithoutLoading() {
    FakeClient client = new FakeClient();

    assertEquals(ZoneId.of("Europe/Tallinn"), source(client).getTimezone());
    assertEquals(0, client.directionRequests);
  }

  /** An outage is reported as the neutral exception the feed knows, not as a client error. */
  @Test
  void reportsAnUnreachableApiAsAnUnavailableSource() {
    FakeClient down = new FakeClient() {
      @Override
      public ListResponse<Direction> getDirections() {
        throw new ProcessingException("connection refused");
      }
    };

    ApplicationException failure = assertThrows(ApplicationException.class, () -> load(down));

    assertEquals(ApplicationError.DATA_SOURCE_UNAVAILABLE, failure.getError());
  }

  /** Every direction is checked as it is read, before any of its events are asked for. */
  @Test
  void refusesADirectionWithoutBothPorts() {
    FakeClient broken = new FakeClient(direction("R?", null, port("R", "Rohuküla"), null));

    ApplicationException failure = assertThrows(ApplicationException.class, () -> load(broken));

    assertEquals(ApplicationError.PRAAMID_DIRECTION_PORT_MISSING, failure.getError());
    assertEquals(List.of(), broken.eventRequests);
  }

  /** A crossing that does not say where it leaves from has no first call to make. */
  @Test
  void refusesADirectionWithNoFromPort() {
    ApplicationException failure = assertThrows(ApplicationException.class,
        () -> PraamidDataSource.validatePorts(direction("RH", null, null, port("H", "Heltermaa"))));

    assertEquals(ApplicationError.PRAAMID_DIRECTION_PORT_MISSING, failure.getError());
    assertTrue(failure.getMessage().contains("RH"), failure.getMessage());
    assertTrue(failure.getMessage().contains("fromPort"), failure.getMessage());
  }

  /** A port with no code cannot be told apart from any other, so it cannot be a stop. */
  @Test
  void refusesAPortWithABlankCode() {
    ApplicationException failure = assertThrows(ApplicationException.class,
        () -> PraamidDataSource.validatePorts(
            direction("RH", null, port("R", "Rohuküla"), port(" ", "Heltermaa"))));

    assertEquals(ApplicationError.PRAAMID_DIRECTION_PORT_MISSING, failure.getError());
  }

  /** Each direction is asked for in pieces of its own days per request, one request per piece. */
  @Test
  void asksForADirectionInPiecesOfItsDaysPerRequest() {
    FakeClient client = new FakeClient();

    source(client).getEvents(VIRTSU_KUIVASTU, nov(1), nov(10));

    assertEquals(List.of(range(1, 4), range(5, 8), range(9, 10)), requestedRanges(client));
  }

  @Test
  void joinsTheAnswersOfEveryPieceInDateOrder() {
    FakeClient client = new FakeClient();
    client.events.put("VK", List.of(sailing("VK-1", 1, 8), sailing("VK-5", 5, 8),
        sailing("VK-9", 9, 8)));

    List<Event> events = source(client).getEvents(VIRTSU_KUIVASTU, nov(1), nov(10));

    assertEquals(List.of("VK-1", "VK-5", "VK-9"), uids(events));
  }

  /**
   * An answer short of its {@code totalCount} is not used: each half of its range is asked for
   * instead, and each half of a half, until every answer is whole.
   */
  @Test
  void halvesARangeWhoseAnswerIsCutOffUntilEveryAnswerIsWhole() {
    FakeClient client = twoSailingsADayOverFourDays(3);

    List<Event> events = source(client).getEvents(ROHUKULA_HELTERMAA, nov(1), nov(4));

    assertEquals(List.of("RH-1-08", "RH-1-16", "RH-2-08", "RH-2-16", "RH-3-08", "RH-3-16",
        "RH-4-08", "RH-4-16"), uids(events));
    assertEquals(List.of(range(1, 4), range(1, 2), range(1, 1), range(2, 2), range(3, 4),
        range(3, 3), range(4, 4)), requestedRanges(client));
  }

  /** Every halving is logged, so that days per request set too high show in the logs. */
  @Test
  void warnsOfEveryRangeItHalves() {
    FakeClient client = twoSailingsADayOverFourDays(3);

    List<LogRecord> warnings = warningsWhile(
        () -> source(client).getEvents(ROHUKULA_HELTERMAA, nov(1), nov(4)));

    assertEquals(List.of(
            "Direction RH has 8 events from 2026-11-01 to 2026-11-04 but the API answered only 3,"
                + " so the range is asked for again in halves: its days per request may be set too high",
            "Direction RH has 4 events from 2026-11-01 to 2026-11-02 but the API answered only 3,"
                + " so the range is asked for again in halves: its days per request may be set too high",
            "Direction RH has 4 events from 2026-11-03 to 2026-11-04 but the API answered only 3,"
                + " so the range is asked for again in halves: its days per request may be set too high"),
        warnings.stream().map(LogRecord::getMessage).toList());
  }

  @Test
  void warnsOfNothingWhenEveryAnswerIsWhole() {
    FakeClient client = twoSailingsADayOverFourDays(MockPraamidApi.PAGE_LIMIT);

    List<LogRecord> warnings = warningsWhile(
        () -> source(client).getEvents(ROHUKULA_HELTERMAA, nov(1), nov(4)));

    assertEquals(List.of(), warnings);
    assertEquals(List.of(range(1, 4)), requestedRanges(client));
  }

  /** A day cannot be split any further, and a timetable with sailings missing is not published. */
  @Test
  void failsWhenASingleDayIsStillCutOff() {
    FakeClient client = twoSailingsADayOverFourDays(1);

    ApplicationException failure = assertThrows(ApplicationException.class,
        () -> source(client).getEvents(ROHUKULA_HELTERMAA, nov(1), nov(4)));

    assertEquals(ApplicationError.PRAAMID_EVENTS_TRUNCATED, failure.getError());
    assertTrue(failure.getMessage().contains("Direction RH has 2 events on 2026-11-01"),
        failure.getMessage());
  }

  private static FakeClient twoSailingsADayOverFourDays(int pageLimit) {
    FakeClient client = new FakeClient();
    client.pageLimit = pageLimit;
    List<Event> sailings = new ArrayList<>();
    for (int day = 1; day <= 4; day++) {
      sailings.add(sailing("RH-" + day + "-08", day, 8));
      sailings.add(sailing("RH-" + day + "-16", day, 16));
    }
    client.events.put("RH", sailings);
    return client;
  }

  private static Event sailing(String uid, int dayOfNovember, int hour) {
    return event(uid, nov(dayOfNovember), LocalTime.of(hour, 0), LocalTime.of(hour, 35));
  }

  private static LocalDate nov(int dayOfMonth) {
    return LocalDate.of(2026, 11, dayOfMonth);
  }

  private static DateRange range(int fromDay, int toDay) {
    return new DateRange(nov(fromDay), nov(toDay));
  }

  private static List<DateRange> requestedRanges(FakeClient client) {
    return client.eventRequests.stream()
        .map(params -> new DateRange(params.getDateFrom(), params.getDateTo()))
        .toList();
  }

  private static List<String> uids(List<Event> events) {
    return events.stream().map(Event::getUid).toList();
  }

  /** The warnings {@link PraamidDataSource} logs while running the given action. */
  private static List<LogRecord> warningsWhile(Runnable action) {
    List<LogRecord> warnings = new ArrayList<>();
    Handler handler = new Handler() {
      @Override
      public void publish(LogRecord record) {
        if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
          warnings.add(record);
        }
      }

      @Override
      public void flush() {
      }

      @Override
      public void close() {
      }
    };
    Logger logger = Logger.getLogger(PraamidDataSource.class.getName());
    logger.addHandler(handler);
    try {
      action.run();
    } finally {
      logger.removeHandler(handler);
    }
    return warnings;
  }

  private static PraamidDataSourceData fetch(PraamidOnlineClient client) {
    return source(client).fetch(FROM, TO);
  }

  private static GtfsDao load(PraamidOnlineClient client) {
    return source(client).load(FROM, TO);
  }

  private static PraamidDataSource source(PraamidOnlineClient client) {
    PraamidDataSource source = new PraamidDataSource();
    source.client = client;
    return source;
  }

  /**
   * Answers with the directions it was given, and the events put in for each direction code (none
   * by default), remembering what it was asked.
   *
   * <p>Like the API, it answers only the events departing in the dates asked for, counts all of
   * them in {@code totalCount} but answers at most {@link #pageLimit}.
   */
  private static class FakeClient implements PraamidOnlineClient {

    private final List<Direction> directions;
    final Map<String, List<Event>> events = new HashMap<>();
    final List<EventQueryParams> eventRequests = new ArrayList<>();
    int directionRequests;
    int pageLimit = MockPraamidApi.PAGE_LIMIT;

    FakeClient(Direction... directions) {
      this.directions = List.of(directions);
    }

    @Override
    public ListResponse<Event> getEventsForDirection(EventQueryParams params) {
      eventRequests.add(params);
      List<Event> departing = events.getOrDefault(params.getDirection(), List.of()).stream()
          .filter(event -> {
            LocalDate departure = event.getDtstart().toInstant()
                .atZone(PraamidAgency.TIMEZONE).toLocalDate();
            return !departure.isBefore(params.getDateFrom())
                && !departure.isAfter(params.getDateTo());
          })
          .toList();
      ListResponse<Event> response = list(departing.stream().limit(pageLimit).toList());
      response.setTotalCount(departing.size());
      return response;
    }

    @Override
    public ListResponse<Direction> getDirections() {
      directionRequests++;
      return list(directions);
    }

    private static <T> ListResponse<T> list(List<T> items) {
      ListResponse<T> response = new ListResponse<>();
      response.setItems(items);
      response.setTotalCount(items.size());
      return response;
    }
  }
}

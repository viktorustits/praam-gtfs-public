package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.logging.ApplicationException;
import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.data;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.direction;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.event;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.instant;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.port;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import ee.praamid.gtfs.datasource.v1.praamid.reference.PortInfo;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.onebusaway.gtfs.model.StopTime;
import org.onebusaway.gtfs.serialization.mappings.StopTimeFieldMappingFactory;

class PraamidStopTimeConverterTest {

  private static final LocalDate DATE = LocalDate.of(2026, 8, 31);

  private static final Direction ROHUKULA_HELTERMAA =
      direction("RH", "Rohukula - Heltermaa", port("R", "Rohukula"), port("H", "Heltermaa"));

  /** A crossing is two calls: away from the near port, into the far one, in that order. */
  @Test
  void callsAtBothPortsOfTheDirectionInOrder() {
    List<StopTime> calls = convert(morningSailing("RH-0730"));

    assertEquals(List.of(PortInfo.R.stopId(), PortInfo.H.stopId()),
        calls.stream().map(call -> call.getStop().getId().getId()).toList());
    assertEquals(List.of(1, 2), calls.stream().map(StopTime::getStopSequence).toList());
    assertEquals("07:30:00", time(calls.get(0).getDepartureTime()));
    assertEquals("08:05:00", time(calls.get(1).getArrivalTime()));
  }

  /** The calls of every sailing, in the order loaded. */
  @Test
  void makesTwoCallsPerSailing() {
    List<StopTime> calls = convert(data(DATE, ROHUKULA_HELTERMAA,
        morningSailing("RH-0730"), morningSailing("RH-0930")));

    assertEquals(List.of("RH-0730", "RH-0730", "RH-0930", "RH-0930"),
        calls.stream().map(call -> call.getTrip().getId().getId()).toList());
  }

  /** In one conversion, the calls share their trips and stops rather than each making copies. */
  @Test
  void sharesTripsAndStopsBetweenCalls() {
    List<StopTime> calls = convert(data(DATE, ROHUKULA_HELTERMAA,
        morningSailing("RH-0730"), morningSailing("RH-0930")));

    assertSame(calls.get(0).getTrip(), calls.get(1).getTrip());
    assertSame(calls.get(0).getStop(), calls.get(2).getStop());
    assertSame(calls.get(1).getStop(), calls.get(3).getStop());
  }

  @Test
  void handsOutAListThatCannotBeChanged() {
    List<StopTime> calls = convert(morningSailing("RH-0730"));

    assertThrows(UnsupportedOperationException.class, calls::clear);
  }

  /** The calls hang off the trip made of the same event, which is the event's own uid. */
  @Test
  void keysEveryCallToTheTripOfItsEvent() {
    List<StopTime> calls = convert(morningSailing("RH-0730"));

    assertEquals(List.of("RH-0730", "RH-0730"),
        calls.stream().map(call -> call.getTrip().getId().getId()).toList());
  }

  /** A ferry does not wait at either end, so a call arrives and departs at the same moment. */
  @Test
  void givesACallNoDwellTime() {
    List<StopTime> calls = convert(morningSailing("RH-0730"));

    assertEquals("07:30:00", time(calls.get(0).getArrivalTime()));
    assertEquals("08:05:00", time(calls.get(1).getDepartureTime()));
  }

  /**
   * The API reports instants; GTFS wants the clock time riders read on the timetable, in the
   * agency's own timezone.
   */
  @Test
  void publishesTimesOnTheAgencysClock() {
    assertEquals("07:30:00", time(convert(morningSailing("RH-0730")).get(0).getDepartureTime()));
  }

  /**
   * A crossing that lands after midnight belongs to the day it sailed, so the arrival runs past
   * 24:00 rather than wrapping to the small hours of a day the trip is not filed under.
   */
  @Test
  void keepsAPastMidnightArrivalOnTheDayItSailed() {
    Event event = morningSailing("RH-2345");
    event.setDtstart(instant(DATE, LocalTime.of(23, 45)));
    event.setDtend(instant(DATE.plusDays(1), LocalTime.of(0, 20)));

    assertEquals("24:20:00", time(convert(event).get(1).getArrivalTime()));
  }

  /** A sailing with no clock times cannot be a trip, and must not be dropped in silence. */
  @Test
  void refusesAnEventWithoutCrossingTimes() {
    Event event = morningSailing("RH-BROKEN");
    event.setDtend(null);

    ApplicationException failure = assertThrows(ApplicationException.class, () -> convert(event));

    assertEquals(ApplicationError.PRAAMID_EVENT_TIME_MISSING, failure.getError());

    assertTrue(failure.getMessage().contains("RH-BROKEN"), failure.getMessage());
  }

  /** A boat cannot land before it left, whatever the API says. */
  @Test
  void refusesACrossingThatLandsBeforeItLeaves() {
    Event event = morningSailing("RH-BACKWARDS");
    event.setDtend(instant(DATE, LocalTime.of(7, 0)));

    ApplicationException failure = assertThrows(ApplicationException.class, () -> convert(event));

    assertEquals(ApplicationError.PRAAMID_EVENT_ARRIVES_BEFORE_DEPARTURE, failure.getError());

    assertTrue(failure.getMessage().contains("RH-BACKWARDS"), failure.getMessage());
  }

  /** The calls of one sailing, loaded for Rohuküla-Heltermaa. */
  private List<StopTime> convert(Event event) {
    return convert(data(DATE, ROHUKULA_HELTERMAA, event));
  }

  private static String time(int secondsSinceMidnight) {
    return StopTimeFieldMappingFactory.getSecondsAsString(secondsSinceMidnight);
  }

  private static Event morningSailing(String uid) {
    return event(uid, DATE, LocalTime.of(7, 30), LocalTime.of(8, 5));
  }

  /** Converts as {@link PraamidFeedConverter} does, with what this kind of entity needs. */
  private static List<StopTime> convert(PraamidDataSourceData data) {
    return PraamidStopTimeConverter.stopTimes(data, PraamidStopConverter.stopsByPortCode(data),
        PraamidTripConverter.tripsByEvent(data, PraamidRouteConverter.routesByDirection(data)));
  }
}

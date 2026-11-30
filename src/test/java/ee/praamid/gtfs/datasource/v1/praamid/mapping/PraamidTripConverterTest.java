package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.logging.ApplicationException;
import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.data;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.noSailings;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.direction;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.event;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.eventWithShip;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.port;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Port;
import ee.praamid.gtfs.datasource.v1.praamid.reference.PortInfo;
import ee.praamid.gtfs.datasource.v1.praamid.reference.ShipInfo;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.onebusaway.gtfs.model.Trip;

class PraamidTripConverterTest {

  /** GTFS {@code wheelchair_accessible} and {@code bikes_allowed}: the ferries take both. */
  private static final int ALLOWED = 1;

  private static final LocalDate DATE = LocalDate.of(2026, 8, 31);
  private static final Direction ROHUKULA_HELTERMAA =
      direction("RH", "Rohukula - Heltermaa", port("R", "Rohukula"), port("H", "Heltermaa"));

  @Test
  void mapsAnEventToATripOnTheRouteOfTheDirectionItSails() {
    Trip trip = convert(morningEvent("RH-2026-08-31-0730"));

    assertEquals("RH-2026-08-31-0730", trip.getId().getId());
    assertEquals("TS", trip.getId().getAgencyId());
    assertEquals("RH", trip.getRoute().getId().getId());
  }

  /** Each sailing is a trip, in the order loaded, and the trips of a direction share its route. */
  @Test
  void makesATripPerSailingSharingTheRouteOfItsDirection() {
    List<Trip> trips = convert(data(DATE, ROHUKULA_HELTERMAA,
        morningEvent("RH-0730"), morningEvent("RH-0930")));

    assertEquals(List.of("RH-0730", "RH-0930"), trips.stream().map(trip -> trip.getId().getId()).toList());
    assertSame(trips.get(0).getRoute(), trips.get(1).getRoute());
  }

  /** A direction with no sailings makes no trips. */
  @Test
  void makesNoTripsForADirectionWithNoSailings() {
    assertEquals(List.of(), convert(noSailings(DATE, ROHUKULA_HELTERMAA)));
  }

  @Test
  void handsOutAListThatCannotBeChanged() {
    List<Trip> trips = convert(data(DATE, ROHUKULA_HELTERMAA, morningEvent("RH-0730")));

    assertThrows(UnsupportedOperationException.class, trips::clear);
  }

  /** The day a sailing runs is the day it departs, so the trip files itself under that service. */
  @Test
  void filesATripUnderTheDayItDepartsOn() {
    assertEquals("20260831", convert(morningEvent("RH-0730")).getServiceId().getId());
  }

  @Test
  void takesTheHeadsignFromTheFarPort() {
    assertEquals(PortInfo.H.portName(), convert(morningEvent("RH-0730")).getTripHeadsign());
  }

  /** The sign says where the boat is going, whichever vessel sails it. */
  @Test
  void signsATripWithTheDestinationEvenWhenTheShipIsKnown() {
    assertEquals(PortInfo.H.portName(),
        convert(eventWithShip("RH-0730", DATE, "LE")).getTripHeadsign());
  }

  /** For a port the table knows, its name is the sign, whatever the API calls the port. */
  @Test
  void prefersTheHardcodedPortNameOverTheApiName() {
    assertEquals(PortInfo.H.portName(), headsignTowards(port("H", "Heltermaa")));
    assertEquals(PortInfo.H.portName(), headsignTowards(port("H", null)));
  }

  /** A port the table has never heard of is signed as the API names it. */
  @Test
  void fallsBackToTheApiNameForAnUnknownPort() {
    assertEquals("Somewhere new", headsignTowards(port("X", "Somewhere new")));
  }

  /** The vessel is how riders tell one sailing from the next, so it names the trip. */
  @Test
  void namesATripAfterItsShip() {
    assertEquals(ShipInfo.LE.shipName(),
        convert(eventWithShip("RH-0730", DATE, "LE")).getTripShortName());
  }

  /** The API's own casing is not ours to rely on. */
  @Test
  void resolvesAShipCodeRegardlessOfCase() {
    assertEquals(ShipInfo.LE.shipName(),
        convert(eventWithShip("RH-0730", DATE, "le")).getTripShortName());
  }

  /** A vessel the table has never heard of is not named by its bare code. */
  @Test
  void leavesTheShortNameUnsetForAnUnknownShip() {
    assertNull(convert(eventWithShip("RH-0730", DATE, "ZZ")).getTripShortName());
  }

  /** An event carrying no ship at all must not blow up the trip it describes. */
  @Test
  void leavesTheShortNameUnsetWhenNoShipIsNamed() {
    assertNull(convert(morningEvent("RH-0730")).getTripShortName());
  }

  /** A ship with no code is the same as no ship: nothing to look the vessel up by. */
  @Test
  void leavesTheShortNameUnsetWhenTheShipHasNoCode() {
    assertNull(convert(eventWithShip("RH-0730", DATE, null)).getTripShortName());
  }

  /** Ferries on these crossings take both, and a consumer should not have to assume it. */
  @Test
  void statesThatFerriesTakeWheelchairsAndBikes() {
    Trip trip = convert(morningEvent("RH-0730"));

    assertEquals(ALLOWED, trip.getWheelchairAccessible());
    assertEquals(ALLOWED, trip.getBikesAllowed());
  }

  /** A sailing with no departure has no day to be filed under. */
  @Test
  void refusesAnEventThatNeverDeparts() {
    Event event = morningEvent("RH-BROKEN");
    event.setDtstart(null);

    ApplicationException failure = assertThrows(ApplicationException.class, () -> convert(event));

    assertEquals(ApplicationError.PRAAMID_EVENT_TIME_MISSING, failure.getError());
  }

  /** The headsign of a morning sailing from Rohuküla to the given port. */
  private static String headsignTowards(Port toPort) {
    Direction direction = direction("RH", "Rohukula - Heltermaa", port("R", "Rohukula"), toPort);
    return convert(data(DATE, direction, morningEvent("RH-0730"))).get(0).getTripHeadsign();
  }

  /** The trip of one sailing, loaded for Rohuküla-Heltermaa. */
  private Trip convert(Event event) {
    return convert(data(DATE, ROHUKULA_HELTERMAA, event)).get(0);
  }

  private static Event morningEvent(String uid) {
    return event(uid, DATE, LocalTime.of(7, 30), LocalTime.of(8, 5));
  }

  /** Converts as {@link PraamidFeedConverter} does, with what this kind of entity needs. */
  private static List<Trip> convert(PraamidDataSourceData data) {
    return List.copyOf(PraamidTripConverter.tripsByEvent(data,
        PraamidRouteConverter.routesByDirection(data)).values());
  }
}

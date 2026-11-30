package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.datasource.v1.praamid.dto.Port;
import ee.praamid.gtfs.datasource.v1.praamid.reference.PortInfo;
import ee.praamid.gtfs.datasource.v1.praamid.reference.ShipInfo;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidAgency;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import org.onebusaway.gtfs.model.Route;
import org.onebusaway.gtfs.model.Trip;

/**
 * Turns every loaded sailing into the trip riders board, on the route of the direction it was
 * loaded for and the service of the day it departs.
 */
final class PraamidTripConverter {

  /** GTFS {@code wheelchair_accessible} and {@code bikes_allowed}: the ferries take both. */
  private static final int ALLOWED = 1;

  private PraamidTripConverter() {
  }

  /**
   * The trips, each under the sailing it was made of, in the order the data lists them.
   *
   * @param routes the routes of the same data, by the direction each was made of
   */
  static Map<Event, Trip> tripsByEvent(PraamidDataSourceData data, Map<Direction, Route> routes) {
    Map<Event, Trip> trips = new LinkedHashMap<>();
    data.eventsByDirection().forEach((direction, events) -> events.forEach(event ->
        trips.put(event, trip(PraamidAgency.TIMEZONE, event, direction, routes.get(direction)))));
    return trips;
  }

  /** @param direction the direction the event was asked for, since the event does not say */
  private static Trip trip(ZoneId zone, Event event, Direction direction, Route route) {
    Trip trip = new Trip();
    trip.setId(PraamidAgency.scoped(event.getUid()));
    trip.setRoute(route);
    trip.setServiceId(PraamidServiceDayConverter.id(EventTimeUtil.departureDate(event, zone)));
    trip.setTripHeadsign(getHeadsign(direction));
    trip.setTripShortName(shipName(event));
    trip.setWheelchairAccessible(ALLOWED);
    trip.setBikesAllowed(ALLOWED);
    return trip;
  }

  /**
   * The sign shows where the boat is going: the far port's name as the port table holds it
   * ({@code Heltermaa sadam}, where the API says {@code Heltermaa}), falling back to the API's name
   * for a port the table does not know.
   */
  private static String getHeadsign(Direction direction) {
    Port port = direction.getToPort();
    return PortInfo.byCode(port.getCode()).map(PortInfo::portName).orElse(port.getName());
  }

  /**
   * The vessel working the sailing, which is how riders tell one crossing from the next. A ship the
   * table cannot name leaves the field unset: its bare code would mean nothing to a rider.
   */
  private static String shipName(Event event) {
    String code = event.getShip() == null ? null : event.getShip().getCode();
    return ShipInfo.byCode(code).map(ShipInfo::shipName).orElse(null);
  }
}

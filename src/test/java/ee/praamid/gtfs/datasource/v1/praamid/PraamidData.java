package ee.praamid.gtfs.datasource.v1.praamid;

import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Port;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Ship;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The shapes the API returns, and the data the source loads, as the source and converter tests need them. */
public final class PraamidData {

  private PraamidData() {
  }

  /** One day's loaded data: one direction with the given sailings. */
  public static PraamidDataSourceData data(LocalDate date, Direction direction, Event... events) {
    return data(date, date, Map.of(direction, List.of(events)));
  }

  /** The directions with no sailings, in the order given. */
  public static PraamidDataSourceData noSailings(LocalDate date, Direction... directions) {
    Map<Direction, List<Event>> eventsByDirection = new LinkedHashMap<>();
    for (Direction direction : directions) {
      eventsByDirection.put(direction, List.of());
    }
    return data(date, date, eventsByDirection);
  }

  public static PraamidDataSourceData data(LocalDate dateFrom, LocalDate dateTo,
                                           Map<Direction, List<Event>> eventsByDirection) {
    return new PraamidDataSourceData(dateFrom, dateTo, eventsByDirection);
  }

  public static Direction direction(String code, String name, Port from, Port to) {
    Direction direction = new Direction();
    direction.setCode(code);
    direction.setName(name);
    direction.setFromPort(from);
    direction.setToPort(to);
    return direction;
  }

  public static Port port(String code, String name) {
    Port port = new Port();
    port.setCode(code);
    port.setName(name);
    return port;
  }

  /** A sailing between two instants of the same day. */
  public static Event event(String uid, LocalDate date, LocalTime departure, LocalTime arrival) {
    Event event = new Event();
    event.setUid(uid);
    event.setDtstart(instant(date, departure));
    event.setDtend(instant(date, arrival));
    return event;
  }

  /** The same sailing, worked by the vessel with the given code. */
  public static Event eventWithShip(String uid, LocalDate date, String shipCode) {
    Event event = event(uid, date, LocalTime.of(7, 30), LocalTime.of(8, 5));
    Ship ship = new Ship();
    ship.setCode(shipCode);
    event.setShip(ship);
    return event;
  }

  public static Date instant(LocalDate date, LocalTime time) {
    return Date.from(date.atTime(time).atZone(PraamidAgency.TIMEZONE).toInstant());
  }
}

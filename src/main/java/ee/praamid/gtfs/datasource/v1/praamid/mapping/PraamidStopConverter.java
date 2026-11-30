package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.datasource.v1.praamid.PraamidAgency;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Port;
import ee.praamid.gtfs.datasource.v1.praamid.reference.PortInfo;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;
import org.onebusaway.gtfs.model.Stop;

/**
 * Turns the ports of the loaded directions into the stops ferries call at, once per port code in
 * the order first met, filling in from the port table what the API leaves out.
 *
 * <p>A port the table knows is identified as the national stop registry identifies it, the same as
 * in the official TS Laevad feed; one it does not know keeps the API's port code as its id.
 */
final class PraamidStopConverter {

  /** GTFS {@code location_type} for a boarding point*/
  private static final int STOP = 0;

  /** GTFS {@code wheelchair_boarding} */
  private static final int ACCESSIBLE = 1;

  private PraamidStopConverter() {
  }

  /**
   * The stops, each under the API code of the port it was made of (not under its stop id, which
   * may be the registry's), in the order first met.
   */
  static Map<String, Stop> stopsByPortCode(PraamidDataSourceData data) {
    Map<String, Stop> stops = new LinkedHashMap<>();
    data.eventsByDirection().keySet().stream()
        .flatMap(direction -> Stream.of(direction.getFromPort(), direction.getToPort()))
        .forEach(port -> stops.computeIfAbsent(port.getCode(), code -> stop(port)));
    return stops;
  }

  private static Stop stop(Port port) {
    Stop stop = new Stop();
    stop.setId(PraamidAgency.scoped(port.getCode()));
    stop.setName(port.getName());
    PortInfo.byCode(port.getCode()).ifPresent(known -> placeAt(stop, known));
    return stop;
  }

  /**
   * Gives a stop the registry's id and code, the coordinates the specification requires and the API
   * does not have, and the description the API has no field for.
   *
   * <p>The name is only a fallback: the API supplies it, and its spelling is the one users of the
   * booking system see, so it is left alone whenever it is there at all.
   */
  private static void placeAt(Stop stop, PortInfo port) {
    stop.setId(PraamidAgency.scoped(port.stopId()));
    stop.setCode(port.stopCode());
    stop.setLat(port.latitude());
    stop.setLon(port.longitude());
    stop.setLocationType(STOP);
    stop.setWheelchairBoarding(ACCESSIBLE);
    stop.setDesc(port.portName());
    if (stop.getName() == null || stop.getName().isBlank()) {
      stop.setName(port.portName());
    }
  }
}

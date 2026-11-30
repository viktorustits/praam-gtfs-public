package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.datasource.v1.praamid.PraamidAgency;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.reference.DirectionInfo;
import java.util.LinkedHashMap;
import java.util.Map;
import org.onebusaway.gtfs.model.Route;

/**
 * Turns every loaded direction into a route, a direction with no sailings in the range included.
 *
 * <p>A direction is what the operator advertises and sells tickets for, so it is the route riders
 * are looking for, one per way across the water. What the API leaves out (a description, the
 * line's colours, the order routes are listed in) is filled in from the direction table.
 */
final class PraamidRouteConverter {

  /** GTFS {@code route_type} for a ferry. */
  private static final int FERRY = 4;

  private PraamidRouteConverter() {
  }

  /** The routes, each under the direction it was made of, in the order the data lists them. */
  static Map<Direction, Route> routesByDirection(PraamidDataSourceData data) {
    Map<Direction, Route> routes = new LinkedHashMap<>();
    data.eventsByDirection().keySet().forEach(direction -> routes.put(direction, route(direction)));
    return routes;
  }

  private static Route route(Direction direction) {
    Route route = new Route();
    route.setId(PraamidAgency.scoped(direction.getCode()));
    route.setAgency(PraamidAgency.PRAAMID);
    route.setType(FERRY);
    route.setShortName(direction.getCode());
    route.setLongName(direction.getName());
    DirectionInfo.byCode(direction.getCode()).ifPresent(known -> decorate(route, known));
    return route;
  }

  /**
   * Gives a route what only the direction table knows. A direction the table has never heard of
   * goes out without it: the fields are optional, and a guessed colour would say nothing true.
   */
  private static void decorate(Route route, DirectionInfo direction) {
    route.setDesc(direction.description());
    route.setColor(direction.color());
    route.setTextColor(direction.textColor());
    route.setSortOrder(direction.sortOrder());
  }
}

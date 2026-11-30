package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.noSailings;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.direction;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.port;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.reference.DirectionInfo;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.onebusaway.gtfs.model.Route;

class PraamidRouteConverterTest {

  /** GTFS {@code route_type} for a ferry. */
  private static final int FERRY = 4;

  private static final LocalDate DATE = LocalDate.of(2026, 8, 31);

  private static final Direction ROHUKULA_HELTERMAA =
      direction("RH", "Rohukula - Heltermaa", port("R", "Rohukula"), port("H", "Heltermaa"));
  private static final Direction HELTERMAA_ROHUKULA =
      direction("HR", "Heltermaa - Rohukula", port("H", "Heltermaa"), port("R", "Rohukula"));

  /** A direction with no sailings in the range is still a route riders can look up. */
  @Test
  void makesARoutePerDirectionInTheOrderLoaded() {
    List<Route> routes = convert(noSailings(DATE, ROHUKULA_HELTERMAA, HELTERMAA_ROHUKULA));

    assertEquals(List.of("RH", "HR"), routes.stream().map(route -> route.getId().getId()).toList());
  }

  @Test
  void mapsADirectionToAFerryRoute() {
    assertEquals(FERRY, route().getType());
  }

  /** The direction is the advertised service, so its code and name are the route's names. */
  @Test
  void namesARouteFromItsDirection() {
    Route route = route();

    assertEquals("RH", route.getShortName());
    assertEquals("Rohukula - Heltermaa", route.getLongName());
  }

  /** What the API has no field for comes from the hardcoded direction table. */
  @Test
  void takesDescriptionColoursAndOrderFromTheHardcodedDirectionTable() {
    Route route = route();

    assertEquals(DirectionInfo.RH.description(), route.getDesc());
    assertEquals(DirectionInfo.RH.color(), route.getColor());
    assertEquals(DirectionInfo.RH.textColor(), route.getTextColor());
    assertEquals(DirectionInfo.RH.sortOrder(), route.getSortOrder());
  }

  /** A direction the table has never heard of is still a route, just an undecorated one. */
  @Test
  void leavesDecorationUnsetForAnUnknownDirection() {
    Direction unknown = direction("XY", "Somewhere - Elsewhere", port("X", "Somewhere"),
        port("Y", "Elsewhere"));
    Route route = convert(noSailings(DATE, unknown)).get(0);

    assertEquals("XY", route.getShortName());
    assertNull(route.getDesc());
    assertNull(route.getColor());
    assertNull(route.getTextColor());
    assertFalse(route.isSortOrderSet());
  }

  /** Every route belongs to the agency derived from the same data, which the feed carries. */
  @Test
  void putsEveryRouteUnderTheAgency() {
    List<Route> routes = convert(noSailings(DATE, ROHUKULA_HELTERMAA, HELTERMAA_ROHUKULA));

    assertTrue(routes.stream().allMatch(route -> route.getAgency().getId().equals("TS")
        && route.getId().getAgencyId().equals("TS")));
  }

  @Test
  void handsOutAListThatCannotBeChanged() {
    List<Route> routes = convert(noSailings(DATE, ROHUKULA_HELTERMAA));

    assertThrows(UnsupportedOperationException.class, routes::clear);
  }

  private Route route() {
    return convert(noSailings(DATE, ROHUKULA_HELTERMAA)).get(0);
  }

  /** Converts as {@link PraamidFeedConverter} does, with what this kind of entity needs. */
  private static List<Route> convert(PraamidDataSourceData data) {
    return List.copyOf(PraamidRouteConverter.routesByDirection(data).values());
  }
}

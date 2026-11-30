package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.data;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.direction;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.event;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.port;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.logging.ApplicationException;
import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidAgency;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.onebusaway.gtfs.model.Agency;
import org.onebusaway.gtfs.model.AgencyAndId;
import org.onebusaway.gtfs.model.Route;
import org.onebusaway.gtfs.model.Stop;
import org.onebusaway.gtfs.model.StopTime;
import org.onebusaway.gtfs.model.Trip;
import org.onebusaway.gtfs.services.GtfsDao;

/**
 * The converters together, as one pass makes the feed: everything is made once, and whatever
 * refers to an entity refers to the very instance the feed carries.
 */
class PraamidFeedConverterTest {

  private static final LocalDate DATE = LocalDate.of(2026, 8, 31);

  private static final Direction ROHUKULA_HELTERMAA = direction("RH", "Rohuküla-Heltermaa",
      port("R", "Rohuküla"), port("H", "Heltermaa"));
  private static final Direction HELTERMAA_ROHUKULA = direction("HR", "Heltermaa-Rohuküla",
      port("H", "Heltermaa"), port("R", "Rohuküla"));

  private final GtfsDao feed = PraamidFeedConverter.convert(data(DATE, DATE.plusDays(1), ordered(
      ROHUKULA_HELTERMAA, List.of(sailing("RH-0730", DATE), sailing("RH-0930", DATE.plusDays(1))),
      HELTERMAA_ROHUKULA, List.of(sailing("HR-0830", DATE)))));

  @Test
  void publishesThePraamidAgency() {
    assertEquals(List.of(PraamidAgency.PRAAMID), List.copyOf(feed.getAllAgencies()));
  }

  @Test
  void makesEveryKindOfEntityOfTheData() {
    assertEquals(2, feed.getAllCalendarDates().size(), "one service per day of the range");
    assertEquals(2, feed.getAllStops().size(), "one stop per port");
    assertEquals(2, feed.getAllRoutes().size(), "one route per direction");
    assertEquals(3, feed.getAllTrips().size(), "one trip per sailing");
    assertEquals(6, feed.getAllStopTimes().size(), "two calls per sailing");
    assertTrue(feed.getAllFeedInfos().isEmpty(),
        "describing the feed is the publishing application's business, not the source's");
  }

  @Test
  void scopesEveryIdToTheAgency() {
    String agency = PraamidAgency.PRAAMID.getId();

    assertTrue(feed.getAllCalendarDates().stream().allMatch(day -> day.getServiceId().getAgencyId().equals(agency)));
    assertTrue(feed.getAllStops().stream().allMatch(stop -> stop.getId().getAgencyId().equals(agency)));
    assertTrue(feed.getAllRoutes().stream().allMatch(route -> route.getAgency() == PraamidAgency.PRAAMID));
    assertTrue(feed.getAllTrips().stream().allMatch(trip -> trip.getId().getAgencyId().equals(agency)));
  }

  /** A trip runs on a service day the feed declares, so it runs at all. */
  @Test
  void runsEveryTripOnADeclaredServiceDay() {
    Set<AgencyAndId> declared = Set.copyOf(feed.getAllCalendarDates().stream().map(day -> day.getServiceId()).toList());

    assertTrue(feed.getAllTrips().stream().allMatch(trip -> declared.contains(trip.getServiceId())));
  }

  @Test
  void runsEveryTripOnTheRouteInstanceTheFeedCarries() {
    Collection<Route> routes = feed.getAllRoutes();

    assertTrue(feed.getAllTrips().stream().allMatch(trip -> containsSame(routes, trip.getRoute())));
  }

  /** Every call is of the very trip and at the very stop the feed carries, not merely equal ones. */
  @Test
  void callsOnTheTripAndStopInstancesTheFeedCarries() {
    Collection<Trip> trips = feed.getAllTrips();
    Collection<Stop> stops = feed.getAllStops();

    for (StopTime call : feed.getAllStopTimes()) {
      assertTrue(containsSame(trips, call.getTrip()), "trip of call " + call);
      assertTrue(containsSame(stops, call.getStop()), "stop of call " + call);
    }
  }

  @Test
  void publishesTheAgencyItsRoutesRunFor() {
    Agency agency = feed.getAllAgencies().iterator().next();

    assertTrue(feed.getAllRoutes().stream().allMatch(route -> route.getAgency() == agency));
  }

  /** A sailing that cannot be published fails the conversion rather than going missing. */
  @Test
  void refusesASailingWithoutTimes() {
    Event noTimes = new Event();
    noTimes.setUid("NO-TIMES");
    PraamidDataSourceData broken = data(DATE, ROHUKULA_HELTERMAA, noTimes);

    ApplicationException failure =
        assertThrows(ApplicationException.class, () -> PraamidFeedConverter.convert(broken));

    assertEquals(ApplicationError.PRAAMID_EVENT_TIME_MISSING, failure.getError());
  }

  private static boolean containsSame(Collection<?> all, Object one) {
    return all.stream().anyMatch(each -> each == one);
  }

  private static Map<Direction, List<Event>> ordered(Direction first, List<Event> firstEvents,
                                                     Direction second, List<Event> secondEvents) {
    Map<Direction, List<Event>> map = new LinkedHashMap<>();
    map.put(first, firstEvents);
    map.put(second, secondEvents);
    return map;
  }

  private static Event sailing(String uid, LocalDate date) {
    return event(uid, date, LocalTime.of(7, 30), LocalTime.of(8, 5));
  }
}

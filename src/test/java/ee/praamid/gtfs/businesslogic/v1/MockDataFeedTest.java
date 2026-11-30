package ee.praamid.gtfs.businesslogic.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.datasource.v1.praamid.MockPraamidApi;
import ee.praamid.gtfs.datasource.v1.praamid.client.PraamidOnlineClient;
import ee.praamid.gtfs.gtfs.archive.GtfsArchive;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.onebusaway.gtfs.model.Stop;
import org.onebusaway.gtfs.model.StopTime;
import org.onebusaway.gtfs.model.Trip;
import org.onebusaway.gtfs.serialization.mappings.StopTimeFieldMappingFactory;
import org.onebusaway.gtfs.services.GtfsDao;

/**
 * Builds a feed through the real {@code PraamidDataSource} and {@link PraamidOnlineClient}, talking
 * HTTP to {@link MockPraamidApi}, which answers with the recorded response bodies in
 * {@code src/test/resources/praamid-mock}.
 *
 * <p>So the client's own request building and JSON parsing are exercised on the data the live
 * service actually sends, extra fields and all.
 *
 * <p>The mock answers with each recorded body as is, so the range spans every recorded event:
 * an event outside it would run on a service day the feed does not declare.
 */
@QuarkusTest
@WithTestResource(MockPraamidApi.class)
class MockDataFeedTest {

  static final LocalDate FROM = LocalDate.of(2026, 11, 12);
  static final LocalDate TO = LocalDate.of(2026, 12, 12);

  @Inject
  GtfsFeedService service;

  private GtfsDao feed;

  @BeforeEach
  void buildFeed() {
    feed = service.buildFeed(FROM, TO);
  }

  @Test
  void makesARoutePerRecordedDirection() {
    assertEquals(Map.of("VK", "Virtsu-Kuivastu", "KV", "Kuivastu-Virtsu",
            "RH", "Rohuküla-Heltermaa", "HR", "Heltermaa-Rohuküla"),
        feed.getAllRoutes().stream().collect(Collectors.toMap(
            route -> route.getId().getId(), route -> route.getLongName())));
  }

  /** The four ports, each placed by the hardcoded port table since the API has no coordinates. */
  @Test
  void makesAStopPerPortWithItsCoordinates() {
    assertEquals(Set.of("93025", "29238", "93023", "133858"), ids(feed.getAllStops(), stop -> stop.getId().getId()));
    assertTrue(feed.getAllStops().stream().allMatch(stop -> stop.getLat() != 0 && stop.getLon() != 0),
        "every recorded port is in the port table, so every stop has a position");
  }

  /** Each recorded event is one trip: every recorded page holds 100. */
  @Test
  void makesATripPerEventDepartingInTheRange() {
    Map<String, Long> tripsPerRoute = feed.getAllTrips().stream().collect(
        Collectors.groupingBy(trip -> trip.getRoute().getId().getId(), Collectors.counting()));

    assertEquals(Map.of("RH", 100L, "HR", 100L, "VK", 100L, "KV", 100L), tripsPerRoute);
    assertEquals(2 * feed.getAllTrips().size(), feed.getAllStopTimes().size(),
        "every sailing makes two calls");
  }

  @Test
  void runsEveryTripOnADeclaredServiceDay() {
    Set<String> declared = ids(feed.getAllCalendarDates(), day -> day.getServiceId().getId());

    assertEquals(TO.toEpochDay() - FROM.toEpochDay() + 1, declared.size());
    assertTrue(feed.getAllTrips().stream()
            .allMatch(trip -> declared.contains(trip.getServiceId().getId())),
        "a trip on an undeclared service never runs");
  }

  /** Every trip is signed with where it is going: each of the four ports is someone's destination. */
  @Test
  void signsEveryTripWithItsDestinationPort() {
    assertEquals(Set.of("Heltermaa sadam", "Rohuküla sadam", "Kuivastu sadam", "Virtsu sadam"),
        ids(feed.getAllTrips(), Trip::getTripHeadsign));
  }

  /** Every recorded event names a vessel the ship table knows, so every trip is named after one. */
  @Test
  void namesEveryTripAfterARecordedVessel() {
    assertEquals(Set.of("Leiger", "Tiiu", "Regula", "Piret", "Tõll"),
        ids(feed.getAllTrips(), Trip::getTripShortName));
  }

  /** The first recorded sailing of the range, as the API reports it, in local time. */
  @Test
  void convertsARecordedSailingToLocalTimes() {
    List<StopTime> calls = feed.getAllStopTimes().stream()
        .filter(call -> call.getTrip().getId().getId()
            .equals("105610668439605738178272438166052063727"))
        .sorted(Comparator.comparingInt(StopTime::getStopSequence))
        .toList();

    assertEquals(List.of("93025@18:10:00", "29238@18:37:00"), calls.stream()
        .map(call -> call.getStop().getId().getId() + "@" + time(call))
        .toList());
  }

  /** A crossing that lands after midnight keeps the day it left on, running past 24:00. */
  @Test
  void keepsLateCrossingsOnTheDayTheyLeft() {
    assertTrue(feed.getAllStopTimes().stream()
            .filter(call -> call.getStopSequence() == 2)
            .anyMatch(call -> call.getArrivalTime() >= 24 * 60 * 60),
        "the recorded data has crossings that land after midnight");
  }

  /**
   * The feed describes itself in {@code feed_info.txt} as published by this application, in the
   * language of the source's agency, for the window built, with a version that is the same for the
   * same recorded data.
   */
  @Test
  void writesAFeedInfoForTheWindowBuilt(@TempDir Path dir) throws IOException {
    GtfsArchive.write(feed, dir);
    List<String> lines = Files.readAllLines(dir.resolve("feed_info.txt"));

    assertEquals(2, lines.size(), "a header and one row: " + lines);
    assertEquals("feed_id,feed_publisher_name,feed_publisher_url,feed_lang,feed_start_date,"
        + "feed_end_date,feed_version", lines.get(0), "feed_id is the library's own addition");
    assertTrue(lines.get(1).matches(
            "praam-gtfs,praam-gtfs,https://github\\.com/viktorustits/praam-gtfs,et,20261112,20261212,20261112-20261212-[0-9a-f]{12}"),
        lines.toString());
    assertEquals(lines.get(1).substring(lines.get(1).lastIndexOf(',') + 1),
        service.buildFeed(FROM, TO).getAllFeedInfos().iterator().next().getVersion(),
        "the same data gives the same version");
  }

  /** Every call is at one of the feed's own stops. */
  @Test
  void callsOnlyAtDeclaredStops() {
    Collection<Stop> stops = feed.getAllStops();

    assertTrue(feed.getAllStopTimes().stream().allMatch(call -> stops.contains(call.getStop())));
  }

  private static <T> Set<String> ids(Collection<T> entities, Function<T, String> id) {
    return entities.stream().map(id).collect(Collectors.toSet());
  }

  private static String time(StopTime call) {
    return StopTimeFieldMappingFactory.getSecondsAsString(call.getDepartureTime());
  }
}

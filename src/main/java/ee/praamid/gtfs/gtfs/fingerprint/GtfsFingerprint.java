package ee.praamid.gtfs.gtfs.fingerprint;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.stream.Stream;
import org.onebusaway.gtfs.services.GtfsDao;

/**
 * A short digest of a feed's timetable, for telling one timetable from another: the same rows
 * always give the same fingerprint, whatever order they are held in, and any changed value gives a
 * different one.
 *
 * <p>Covers the files this application writes, apart from {@code feed_info.txt}, which is what the
 * fingerprint goes into: agencies, service dates, stops, routes, trips and stop times.
 */
public final class GtfsFingerprint {

  /** Hex digits kept: enough to tell timetables apart, short enough to read. */
  static final int LENGTH = 12;

  private GtfsFingerprint() {
  }

  /** The first {@value #LENGTH} hex digits of SHA-256 over one canonical line per row, sorted. */
  public static String of(GtfsDao feed) {
    MessageDigest digest = sha256();
    rows(feed).sorted().forEach(row -> digest.update((row + "\n").getBytes(StandardCharsets.UTF_8)));
    return HexFormat.of().formatHex(digest.digest()).substring(0, LENGTH);
  }

  private static Stream<String> rows(GtfsDao feed) {
    return Stream.of(
        feed.getAllAgencies().stream().map(agency -> row("agency", agency.getId(),
            agency.getName(), agency.getUrl(), agency.getTimezone(), agency.getLang(),
            agency.getPhone(), agency.getFareUrl(), agency.getEmail())),
        feed.getAllCalendarDates().stream().map(day -> row("service", day.getServiceId(),
            day.getDate().getAsString(), day.getExceptionType())),
        feed.getAllStops().stream().map(stop -> row("stop", stop.getId(), stop.getCode(),
            stop.getName(), stop.getDesc(), stop.getLat(), stop.getLon(),
            stop.getLocationType(), stop.getWheelchairBoarding())),
        feed.getAllRoutes().stream().map(route -> row("route", route.getId(),
            route.getShortName(), route.getLongName(), route.getDesc(), route.getType(),
            route.getColor(), route.getTextColor(), route.getSortOrder())),
        feed.getAllTrips().stream().map(trip -> row("trip", trip.getId(), trip.getRoute().getId(),
            trip.getServiceId(), trip.getTripShortName(), trip.getTripHeadsign(),
            trip.getWheelchairAccessible(), trip.getBikesAllowed())),
        feed.getAllStopTimes().stream().map(call -> row("call", call.getTrip().getId(),
            call.getStop().getId(), call.getStopSequence(), call.getArrivalTime(),
            call.getDepartureTime()))
    ).flatMap(rows -> rows);
  }

  private static String row(Object... fields) {
    return String.join("\u001f", Stream.of(fields).map(Objects::toString).toList());
  }

  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("every Java platform has SHA-256", e);
    }
  }
}

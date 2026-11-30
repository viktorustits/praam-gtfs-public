package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.datasource.v1.praamid.PraamidAgency;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import ee.praamid.gtfs.logging.ApplicationError;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.onebusaway.gtfs.model.Stop;
import org.onebusaway.gtfs.model.StopTime;
import org.onebusaway.gtfs.model.Trip;

/**
 * Turns every loaded sailing into the two calls it makes: away from its direction's near port, into
 * the far one.
 *
 * <p>A ferry does not wait at either end, so a call arrives and departs at the same moment. The
 * calls refer to the very trips and stops made of the same data.
 */
final class PraamidStopTimeConverter {

  private PraamidStopTimeConverter() {
  }

  /**
   * @param stops the stops of the same data, by port code
   * @param trips the trips of the same data, by the sailing each was made of
   */
  static List<StopTime> stopTimes(PraamidDataSourceData data, Map<String, Stop> stops,
                                  Map<Event, Trip> trips) {
    ZoneId zone = PraamidAgency.TIMEZONE;
    List<StopTime> stopTimes = new ArrayList<>();
    data.eventsByDirection().forEach((direction, events) -> {
      Stop from = stops.get(direction.getFromPort().getCode());
      Stop to = stops.get(direction.getToPort().getCode());
      for (Event event : events) {
        stopTimes.addAll(calls(zone, event, trips.get(event), from, to));
      }
    });
    return List.copyOf(stopTimes);
  }

  private static List<StopTime> calls(ZoneId zone, Event event, Trip trip, Stop from, Stop to) {
    LocalDateTime departure = EventTimeUtil.departure(event, zone);
    LocalDateTime arrival = EventTimeUtil.arrival(event, zone);
    if (arrival.isBefore(departure)) {
      throw ApplicationError.PRAAMID_EVENT_ARRIVES_BEFORE_DEPARTURE.withArgs(event.getUid(), arrival, departure);
    }
    LocalDateTime midnight = departure.toLocalDate().atStartOfDay();
    return List.of(
        stopTime(trip, from, 1, secondsSince(midnight, departure)),
        stopTime(trip, to, 2, secondsSince(midnight, arrival)));
  }

  private static StopTime stopTime(Trip trip, Stop stop, int sequence, int time) {
    StopTime stopTime = new StopTime();
    stopTime.setTrip(trip);
    stopTime.setStop(stop);
    stopTime.setStopSequence(sequence);
    stopTime.setArrivalTime(time);
    stopTime.setDepartureTime(time);
    return stopTime;
  }

  /**
   * The clock time riders read, counted from midnight of the day the sailing departs: a crossing
   * that lands after midnight runs past 24:00 rather than wrapping into a day the trip is not filed
   * under.
   */
  private static int secondsSince(LocalDateTime midnight, LocalDateTime time) {
    return Math.toIntExact(Duration.between(midnight, time).toSeconds());
  }
}

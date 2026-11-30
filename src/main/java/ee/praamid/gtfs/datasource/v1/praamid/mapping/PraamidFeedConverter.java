package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.datasource.v1.praamid.PraamidAgency;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import java.util.List;
import java.util.Map;
import org.onebusaway.gtfs.impl.GtfsDaoImpl;
import org.onebusaway.gtfs.model.Route;
import org.onebusaway.gtfs.model.Stop;
import org.onebusaway.gtfs.model.StopTime;
import org.onebusaway.gtfs.model.Trip;
import org.onebusaway.gtfs.services.GtfsMutableDao;

/**
 * Turns what {@code PraamidDataSource} fetched into the GTFS feed, in one pass.
 *
 * <p>Each kind of entity is made once, and whatever refers to it (a trip to its route, a call to
 * its trip and stop) refers to that very instance. Asks nothing of the API: everything it needs is
 * in the data.
 */
public final class PraamidFeedConverter {

  private PraamidFeedConverter() {
  }

  /**
   * @throws IllegalArgumentException if the data cannot be made into a feed
   */
  public static GtfsMutableDao convert(PraamidDataSourceData data) {
    Map<String, Stop> stops = PraamidStopConverter.stopsByPortCode(data);
    Map<Direction, Route> routes = PraamidRouteConverter.routesByDirection(data);
    Map<Event, Trip> trips = PraamidTripConverter.tripsByEvent(data, routes);
    List<StopTime> stopTimes = PraamidStopTimeConverter.stopTimes(data, stops, trips);

    GtfsMutableDao feed = new GtfsDaoImpl();
    feed.saveEntity(PraamidAgency.PRAAMID);
    PraamidServiceDayConverter.serviceDays(data).forEach(feed::saveEntity);
    stops.values().forEach(feed::saveEntity);
    routes.values().forEach(feed::saveEntity);
    trips.values().forEach(feed::saveEntity);
    stopTimes.forEach(feed::saveEntity);
    return feed;
  }
}

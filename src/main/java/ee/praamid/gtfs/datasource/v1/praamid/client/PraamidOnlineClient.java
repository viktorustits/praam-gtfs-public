package ee.praamid.gtfs.datasource.v1.praamid.client;

import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import ee.praamid.gtfs.datasource.v1.praamid.dto.EventQueryParams;
import ee.praamid.gtfs.datasource.v1.praamid.dto.ListResponse;
import io.quarkus.cache.CacheResult;
import jakarta.ws.rs.BeanParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

@RegisterRestClient(configKey = PraamidClientConfig.PREFIX)
@Metered
public interface PraamidOnlineClient {

  /**
   * The sailings of one direction departing between two dates, both inclusive.
   *
   * <p>The events come back without their direction set, since it is the one asked for.
   *
   * @param params the direction, date and time range and weekdays to ask for
   * @return the direction's events in that range
   */
  @GET
  @Path("/events")
  @CacheResult(cacheName = PraamidClientConfig.PREFIX + "-events")
  ListResponse<Event> getEventsForDirection(@BeanParam EventQueryParams params);

  @GET
  @Path("/directions")
  @CacheResult(cacheName = PraamidClientConfig.PREFIX + "-directions")
  ListResponse<Direction> getDirections();
}

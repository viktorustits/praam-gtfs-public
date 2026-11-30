package ee.praamid.gtfs.datasource.v1.praamid;

import ee.praamid.gtfs.datasource.v1.praamid.EventQueryRangeUtil.DateRange;
import ee.praamid.gtfs.datasource.v1.praamid.client.PraamidOnlineClient;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import ee.praamid.gtfs.datasource.v1.praamid.dto.EventQueryParams;
import ee.praamid.gtfs.datasource.v1.praamid.dto.ListResponse;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Port;
import ee.praamid.gtfs.datasource.v1.praamid.mapping.PraamidFeedConverter;
import ee.praamid.gtfs.datasource.v1.DataSource;
import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.logging.ApplicationException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;
import org.onebusaway.gtfs.services.GtfsMutableDao;

/**
 * The Praamid API as a {@link DataSource}.
 *
 * <p>Everything about asking the API lives here: which query parameters it wants, how its answers
 * are wrapped, and which of its answers are too broken to use. What is left is
 * {@link PraamidDataSourceData}, which {@link PraamidFeedConverter} turns into GTFS.
 */
@ApplicationScoped
public class PraamidDataSource implements DataSource {

  private static final Logger LOG = Logger.getLogger(PraamidDataSource.class);

  @Inject
  @RestClient
  PraamidOnlineClient client;

  @Override
  public ZoneId getTimezone() {
    return PraamidAgency.TIMEZONE;
  }

  /**
   * {@inheritDoc}
   *
   * @throws ApplicationException {@link ApplicationError#DATA_SOURCE_UNAVAILABLE} if the API cannot
   *                               be reached or refuses the request
   * @throws ApplicationException another error if what the API answered cannot be made into a feed
   */
  @Override
  public GtfsMutableDao load(LocalDate dateFrom, LocalDate dateTo) {
    return PraamidFeedConverter.convert(fetch(dateFrom, dateTo));
  }

  /**
   * Everything the feed of the range is made of, as the API answered it: one request for the
   * directions, and one per direction for its sailings. Converting it asks the API nothing more.
   *
   * @throws ApplicationException {@link ApplicationError#DATA_SOURCE_UNAVAILABLE} if the API cannot
   *                               be reached or refuses the request
   * @throws ApplicationException {@link ApplicationError#PRAAMID_DIRECTION_PORT_MISSING} if a
   *                               direction does not name both of its ports
   */
  PraamidDataSourceData fetch(LocalDate dateFrom, LocalDate dateTo) {
    Map<Direction, List<Event>> eventsByDirection = new LinkedHashMap<>();
    for (Direction direction : getDirections()) {
      eventsByDirection.put(direction, getConfirmedEvents(direction, dateFrom, dateTo));
    }
    return new PraamidDataSourceData(dateFrom, dateTo, eventsByDirection);
  }

  /**
   * Every direction the operator runs.
   *
   * @throws ApplicationException {@link ApplicationError#DATA_SOURCE_UNAVAILABLE} if the API cannot
   *                               be reached or refuses the request
   * @throws ApplicationException {@link ApplicationError#PRAAMID_DIRECTION_PORT_MISSING} if a
   *                               direction does not name both of its ports
   */
  List<Direction> getDirections() {
    List<Direction> directions = getItems(client::getDirections);
    directions.forEach(PraamidDataSource::validatePorts);
    return directions;
  }

  /**
   * The confirmed sailings of one direction departing between two dates, both inclusive.
   *
   * <p>The API answers at most {@value EventQueryRangeUtil#API_PAGE_LIMIT} events per request and
   * cannot be paged, so the range is asked for in the pieces {@link EventQueryRangeUtil} cuts it
   * into, one request each, and the answers are joined in date order.
   *
   * @throws ApplicationException {@link ApplicationError#DATA_SOURCE_UNAVAILABLE} if the API cannot
   *                               be reached or refuses the request
   * @throws ApplicationException {@link ApplicationError#PRAAMID_EVENTS_TRUNCATED} if a single day
   *                               has more events than the API answers at once
   */
  List<Event> getConfirmedEvents(Direction direction, LocalDate dateFrom, LocalDate dateTo) {
    List<Event> events = new ArrayList<>();
    for (DateRange range : EventQueryRangeUtil.split(direction.getCode(), dateFrom, dateTo)) {
      events.addAll(getConfirmedEvents(direction, range));
    }
    return events;
  }

  /**
   * The confirmed sailings of one direction in one range. An answer short of its
   * {@code totalCount} is thrown away and each half of the range asked for instead, until every
   * answer is whole.
   */
  private List<Event> getConfirmedEvents(Direction direction, DateRange range) {
    EventQueryParams params = new EventQueryParams();
    params.setDirection(direction.getCode());
    params.setDateFrom(range.dateFrom());
    params.setDateTo(range.dateTo());
    ListResponse<Event> response = getResponse(() -> client.getEventsForDirection(params));
    if (!EventQueryRangeUtil.isTruncated(response)) {
      return itemsOf(response);
    }
    if (EventQueryRangeUtil.isSingleDay(range)) {
      throw ApplicationError.PRAAMID_EVENTS_TRUNCATED.withArgs(direction.getCode(),
          response.getTotalCount(), range.dateFrom(), itemsOf(response).size());
    }
    LOG.warnf(ApplicationError.PRAAMID_EVENTS_RANGE_HALVED.getMessage(), direction.getCode(),
        response.getTotalCount(), range.dateFrom(), range.dateTo(), itemsOf(response).size());
    List<Event> events = new ArrayList<>();
    for (DateRange half : EventQueryRangeUtil.halve(range)) {
      events.addAll(getConfirmedEvents(direction, half));
    }
    return events;
  }

  /**
   * A direction is a crossing between two ports, and the stops, trips and calls of the feed are all
   * made of those ports: without both there is nothing to publish for it.
   */
  static void validatePorts(Direction direction) {
    validatePort(direction, direction.getFromPort(), "fromPort");
    validatePort(direction, direction.getToPort(), "toPort");
  }

  private static void validatePort(Direction direction, Port port, String field) {
    if (port == null || port.getCode() == null || port.getCode().isBlank()) {
      throw ApplicationError.PRAAMID_DIRECTION_PORT_MISSING.withArgs(direction.getCode(), field);
    }
  }

  /**
   * Asks the API for a list, turning a failed request into
   * {@link ApplicationError#DATA_SOURCE_UNAVAILABLE}. An
   * answer with no list in it has nothing in it.
   */
  private static <T> List<T> getItems(Supplier<ListResponse<T>> request) {
    return itemsOf(getResponse(request));
  }

  /**
   * Asks the API, turning a failed request into {@link ApplicationError#DATA_SOURCE_UNAVAILABLE}.
   */
  private static <T> ListResponse<T> getResponse(Supplier<ListResponse<T>> request) {
    try {
      return request.get();
    } catch (WebApplicationException | ProcessingException e) {
      throw ApplicationError.DATA_SOURCE_UNAVAILABLE.withArgs("The Praamid API", e.getMessage(), e);
    }
  }

  /** The list in an answer; an answer with no list in it has nothing in it. */
  private static <T> List<T> itemsOf(ListResponse<T> response) {
    return response == null || response.getItems() == null ? List.of() : response.getItems();
  }
}

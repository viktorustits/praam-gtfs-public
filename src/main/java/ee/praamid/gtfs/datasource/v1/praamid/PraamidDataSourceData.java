package ee.praamid.gtfs.datasource.v1.praamid;

import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What {@link PraamidDataSource} fetched from the API, as the API answered it. Turning it into GTFS
 * is {@code mapping.PraamidFeedConverter}'s business.
 *
 * @param dateFrom          the first departure date loaded
 * @param dateTo            the last departure date loaded, not before {@code dateFrom}
 * @param eventsByDirection every direction the operator runs, in the order the API lists them,
 *                          with its confirmed sailings of the range; each direction names both of
 *                          its ports
 */
public record PraamidDataSourceData(LocalDate dateFrom, LocalDate dateTo,
                                    Map<Direction, List<Event>> eventsByDirection) {

  /** Keeps a copy that cannot be changed, in the order given. */
  public PraamidDataSourceData {
    Objects.requireNonNull(dateFrom, "dateFrom");
    Objects.requireNonNull(dateTo, "dateTo");
    Map<Direction, List<Event>> copy = new LinkedHashMap<>();
    eventsByDirection.forEach((direction, events) -> copy.put(direction, List.copyOf(events)));
    eventsByDirection = Collections.unmodifiableMap(copy);
  }
}

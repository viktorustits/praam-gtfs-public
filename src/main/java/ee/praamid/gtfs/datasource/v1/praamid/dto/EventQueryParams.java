package ee.praamid.gtfs.datasource.v1.praamid.dto;

import jakarta.ws.rs.QueryParam;
import java.time.LocalDate;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * The query of an events request: which direction's sailings, between which departure dates and
 * times, of which status and on which weekdays.
 *
 * <p>Equal queries are equal objects, so that the client's cache can tell a repeated request.
 */
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode
@ToString
public class EventQueryParams {

  /** The direction's code, as in {@code Direction.code}. */
  @QueryParam("direction")
  private String direction;

  /** The first departure date, inclusive. */
  @QueryParam("departure-date-from")
  private LocalDate dateFrom;

  /** The last departure date, inclusive. */
  @QueryParam("departure-date-to")
  private LocalDate dateTo;

  /** The earliest departure time of day as {@code HHmm}; by default the start of the day. */
  @QueryParam("time-from")
  private Integer timeFrom = 0;

  /** The latest departure time of day as {@code HHmm}; by default the end of the day. */
  @QueryParam("time-to")
  private Integer timeTo = 2400;

  /** The event status to include; by default only sailings the operator has committed to. */
  @QueryParam("status")
  private String status = "CONFIRMED";

  /**
   * The ISO weekdays to include, comma separated; by default every one, so that the date range
   * alone decides which days are asked for.
   */
  @QueryParam("weekdays")
  private String weekdays = "1,2,3,4,5,6,7";
}

package ee.praamid.gtfs.datasource.v1.praamid;

import ee.praamid.gtfs.datasource.v1.praamid.dto.ListResponse;
import ee.praamid.gtfs.datasource.v1.praamid.reference.DirectionInfo;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Splits the date range of an events request into pieces small enough for the API to answer in
 * full.
 *
 * <p>The events endpoint returns at most {@value #API_PAGE_LIMIT} events per request and cannot be
 * paged, even when its {@code totalCount} says there are more. A direction is therefore asked for
 * a few days at a time, as many days as its busiest stretch is sure to fit in one answer: busier
 * crossings get fewer days per request.
 *
 * <p>The days per request are a guess at how busy a crossing is. Should one answer still come back
 * short of its {@code totalCount}, its range is {@linkplain #halve halved} and asked for again,
 * down to a single day.
 */
final class EventQueryRangeUtil {

  /** The most events the API returns for one request. */
  static final int API_PAGE_LIMIT = 100;

  /** Days per request for a direction not in {@link #DAYS_PER_REQUEST}, the safest choice. */
  static final int DEFAULT_DAYS_PER_REQUEST = 1;

  /** How many days of each direction fit in one request without reaching the API's limit. */
  private static final Map<DirectionInfo, Integer> DAYS_PER_REQUEST = new EnumMap<>(Map.of(
      DirectionInfo.VK, 4,
      DirectionInfo.KV, 4,
      DirectionInfo.RH, 10,
      DirectionInfo.HR, 10
  ));

  private EventQueryRangeUtil() {
  }

  /** A range of departure dates, both inclusive. */
  record DateRange(LocalDate dateFrom, LocalDate dateTo) {
  }

  /**
   * The ranges to ask for the direction's events between two dates, both inclusive: consecutive,
   * not overlapping, covering every day from {@code dateFrom} to {@code dateTo} and in that order.
   * Empty if {@code dateTo} is before {@code dateFrom}.
   *
   * @param directionCode the direction's code, as in {@code Direction.code}
   */
  static List<DateRange> split(String directionCode, LocalDate dateFrom, LocalDate dateTo) {
    int daysPerRequest = daysPerRequest(directionCode);
    List<DateRange> ranges = new ArrayList<>();
    LocalDate from = dateFrom;
    while (!from.isAfter(dateTo)) {
      LocalDate to = min(from.plusDays(daysPerRequest - 1L), dateTo);
      ranges.add(new DateRange(from, to));
      from = to.plusDays(1);
    }
    return ranges;
  }

  /**
   * The range cut in two halves, consecutive and not overlapping, the first one the longer if the
   * days do not split evenly. Only for a range of more than one day.
   *
   * @throws IllegalArgumentException if the range is a single day
   */
  static List<DateRange> halve(DateRange range) {
    if (isSingleDay(range)) {
      throw new IllegalArgumentException("A single day cannot be halved: " + range);
    }
    long days = ChronoUnit.DAYS.between(range.dateFrom(), range.dateTo()) + 1;
    LocalDate firstTo = range.dateFrom().plusDays((days + 1) / 2 - 1);
    return List.of(
        new DateRange(range.dateFrom(), firstTo),
        new DateRange(firstTo.plusDays(1), range.dateTo()));
  }

  /** Whether the range is one day only, which cannot be split any further. */
  static boolean isSingleDay(DateRange range) {
    return !range.dateFrom().isBefore(range.dateTo());
  }

  /**
   * Whether the API left events out of its answer: it says there are more of them than it gave.
   * An answer without a {@code totalCount} is taken to be whole.
   */
  static boolean isTruncated(ListResponse<?> response) {
    if (response == null || response.getTotalCount() == null) {
      return false;
    }
    int returned = response.getItems() == null ? 0 : response.getItems().size();
    return response.getTotalCount() > returned;
  }

  /** How many days of the direction to ask for in one request. */
  static int daysPerRequest(String directionCode) {
    return DirectionInfo.byCode(directionCode)
        .map(DAYS_PER_REQUEST::get)
        .orElse(DEFAULT_DAYS_PER_REQUEST);
  }

  private static LocalDate min(LocalDate a, LocalDate b) {
    return a.isBefore(b) ? a : b;
  }
}

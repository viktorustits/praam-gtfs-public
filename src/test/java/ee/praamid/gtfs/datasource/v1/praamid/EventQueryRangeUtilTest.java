package ee.praamid.gtfs.datasource.v1.praamid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.datasource.v1.praamid.EventQueryRangeUtil.DateRange;
import ee.praamid.gtfs.datasource.v1.praamid.dto.ListResponse;
import ee.praamid.gtfs.datasource.v1.praamid.reference.DirectionInfo;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class EventQueryRangeUtilTest {

  private static final LocalDate DAY = LocalDate.of(2026, 11, 1);

  /** Every known direction has days per request of its own, not the fallback for an unknown one. */
  @Test
  void knowsTheDaysPerRequestOfEveryDirection() {
    for (DirectionInfo direction : DirectionInfo.values()) {
      assertTrue(EventQueryRangeUtil.daysPerRequest(direction.code()) > 0, direction.code());
    }
    assertEquals(4, EventQueryRangeUtil.daysPerRequest("VK"));
    assertEquals(4, EventQueryRangeUtil.daysPerRequest("KV"));
    assertEquals(10, EventQueryRangeUtil.daysPerRequest("RH"));
    assertEquals(10, EventQueryRangeUtil.daysPerRequest("HR"));
  }

  /** The code is matched as {@link DirectionInfo#byCode} matches it, whatever its case. */
  @Test
  void readsTheDirectionCodeInAnyCase() {
    assertEquals(EventQueryRangeUtil.daysPerRequest("VK"), EventQueryRangeUtil.daysPerRequest("vk"));
  }

  /** A direction the table has never heard of is asked for a day at a time, to be safe. */
  @Test
  void asksForAnUnknownOrMissingDirectionADayAtATime() {
    assertEquals(EventQueryRangeUtil.DEFAULT_DAYS_PER_REQUEST,
        EventQueryRangeUtil.daysPerRequest("XX"));
    assertEquals(EventQueryRangeUtil.DEFAULT_DAYS_PER_REQUEST,
        EventQueryRangeUtil.daysPerRequest(null));
  }

  @Test
  void splitsARangeIntoPiecesOfTheDirectionsDaysCuttingTheLastShort() {
    assertEquals(List.of(range(1, 4), range(5, 8), range(9, 10)),
        EventQueryRangeUtil.split("VK", day(1), day(10)));
  }

  @Test
  void keepsARangeNoLongerThanTheDirectionsDaysWhole() {
    assertEquals(List.of(range(1, 10)), EventQueryRangeUtil.split("HR", day(1), day(10)));
    assertEquals(List.of(range(1, 1)), EventQueryRangeUtil.split("HR", day(1), day(1)));
  }

  @Test
  void splitsAnUnknownDirectionIntoSingleDays() {
    assertEquals(List.of(range(1, 1), range(2, 2), range(3, 3)),
        EventQueryRangeUtil.split("XX", day(1), day(3)));
  }

  /** A range across a month end is split by days, not by the day of the month. */
  @Test
  void splitsARangeAcrossTheEndOfAMonth() {
    assertEquals(
        List.of(new DateRange(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 2)),
            new DateRange(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 3))),
        EventQueryRangeUtil.split("VK", LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 3)));
  }

  @Test
  void splitsARangeEndingBeforeItStartsIntoNothing() {
    assertEquals(List.of(), EventQueryRangeUtil.split("VK", day(2), day(1)));
  }

  @Test
  void halvesAnEvenRangeEvenly() {
    assertEquals(List.of(range(1, 2), range(3, 4)), EventQueryRangeUtil.halve(range(1, 4)));
  }

  /** The day left over goes to the first half. */
  @Test
  void givesTheFirstHalfTheDayLeftOver() {
    assertEquals(List.of(range(1, 3), range(4, 5)), EventQueryRangeUtil.halve(range(1, 5)));
  }

  @Test
  void halvesTwoDaysIntoOneEach() {
    assertEquals(List.of(range(1, 1), range(2, 2)), EventQueryRangeUtil.halve(range(1, 2)));
  }

  @Test
  void refusesToHalveASingleDay() {
    assertThrows(IllegalArgumentException.class, () -> EventQueryRangeUtil.halve(range(1, 1)));
  }

  @Test
  void tellsASingleDayFromALongerRange() {
    assertTrue(EventQueryRangeUtil.isSingleDay(range(1, 1)));
    assertFalse(EventQueryRangeUtil.isSingleDay(range(1, 2)));
  }

  /** The API counting more events than it answered is the only sign that it left some out. */
  @Test
  void seesAnAnswerWithFewerItemsThanItsTotalCountAsCutOff() {
    assertTrue(EventQueryRangeUtil.isTruncated(response(101, 100)));
  }

  @Test
  void seesAnAnswerWithAllItsItemsAsWhole() {
    assertFalse(EventQueryRangeUtil.isTruncated(response(100, 100)));
    assertFalse(EventQueryRangeUtil.isTruncated(response(0, 0)));
  }

  /** Without a count there is nothing to tell a cut off answer by, so it is taken as it is. */
  @Test
  void takesAnAnswerWithoutTotalCountAsWhole() {
    assertFalse(EventQueryRangeUtil.isTruncated(response(null, 100)));
    assertFalse(EventQueryRangeUtil.isTruncated(null));
  }

  /** Counting events and answering none of them is the most cut off an answer can be. */
  @Test
  void seesAnAnswerWithACountButNoItemsAsCutOff() {
    ListResponse<Object> response = new ListResponse<>();
    response.setTotalCount(5);

    assertTrue(EventQueryRangeUtil.isTruncated(response));
  }

  private static ListResponse<Object> response(Integer totalCount, int items) {
    ListResponse<Object> response = new ListResponse<>();
    response.setTotalCount(totalCount);
    response.setItems(Collections.nCopies(items, new Object()));
    return response;
  }

  private static DateRange range(int fromDay, int toDay) {
    return new DateRange(day(fromDay), day(toDay));
  }

  private static LocalDate day(int dayOfMonth) {
    return DAY.withDayOfMonth(dayOfMonth);
  }
}

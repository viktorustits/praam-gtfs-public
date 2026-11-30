package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.data;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.onebusaway.gtfs.model.ServiceCalendarDate;

class PraamidServiceDayConverterTest {

  private static final LocalDate DATE = LocalDate.of(2026, 8, 31);

  /** Every day of the range, both ends inclusive, even with nothing sailing on any of them. */
  @Test
  void declaresAServiceForEveryDayOfTheRange() {
    List<ServiceCalendarDate> days = convert(data(DATE, DATE.plusDays(2), Map.of()));

    assertEquals(List.of("20260831", "20260901", "20260902"),
        days.stream().map(day -> day.getServiceId().getId()).toList());
  }

  /** The loaded day is added as a date of service, not described as a weekly pattern. */
  @Test
  void filesTheDayAsAnAddedServiceDateNamedAfterIt() {
    ServiceCalendarDate day = convert(data(DATE, DATE, Map.of())).get(0);

    assertEquals("20260831", day.getServiceId().getId());
    assertEquals("20260831", day.getDate().getAsString());
    assertEquals(ServiceCalendarDate.EXCEPTION_TYPE_ADD, day.getExceptionType());
  }

  @Test
  void scopesTheServiceIdToTheAgency() {
    assertTrue(convert(data(DATE, DATE.plusDays(1), Map.of())).stream()
        .allMatch(day -> day.getServiceId().getAgencyId().equals("TS")));
  }

  @Test
  void handsOutAListThatCannotBeChanged() {
    List<ServiceCalendarDate> days = convert(data(DATE, DATE, Map.of()));

    assertThrows(UnsupportedOperationException.class, days::clear);
  }

  /** Converts as {@link PraamidFeedConverter} does, with what this kind of entity needs. */
  private static List<ServiceCalendarDate> convert(PraamidDataSourceData data) {
    return PraamidServiceDayConverter.serviceDays(data);
  }
}

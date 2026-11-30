package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.datasource.v1.praamid.PraamidAgency;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.onebusaway.gtfs.model.AgencyAndId;
import org.onebusaway.gtfs.model.ServiceCalendarDate;
import org.onebusaway.gtfs.model.calendar.ServiceDate;

/**
 * Describes every day of the loaded range as a service of its own, both ends inclusive, whether or
 * not anything sails on it.
 *
 * <p>The API answers with the sailings of concrete dates rather than a weekly pattern, so there is
 * no weekly pattern to state: each day is simply added as a date of service, named after itself,
 * and every trip departing that day runs on it.
 */
final class PraamidServiceDayConverter {

  private static final DateTimeFormatter SERVICE_ID = DateTimeFormatter.BASIC_ISO_DATE;

  private PraamidServiceDayConverter() {
  }

  static List<ServiceCalendarDate> serviceDays(PraamidDataSourceData data) {
    return data.dateFrom().datesUntil(data.dateTo().plusDays(1))
        .map(PraamidServiceDayConverter::serviceDay)
        .toList();
  }

  /** The service of one day is named after the day itself, e.g. {@code 20260831}. */
  static AgencyAndId id(LocalDate date) {
    return PraamidAgency.scoped(date.format(SERVICE_ID));
  }

  private static ServiceCalendarDate serviceDay(LocalDate date) {
    ServiceCalendarDate day = new ServiceCalendarDate();
    day.setServiceId(id(date));
    day.setDate(new ServiceDate(date.getYear(), date.getMonthValue(), date.getDayOfMonth()));
    day.setExceptionType(ServiceCalendarDate.EXCEPTION_TYPE_ADD);
    return day;
  }
}

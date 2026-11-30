package ee.praamid.gtfs.businesslogic.v1;

import ee.praamid.gtfs.gtfs.fingerprint.GtfsFingerprint;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.onebusaway.gtfs.model.Agency;
import org.onebusaway.gtfs.model.FeedInfo;
import org.onebusaway.gtfs.model.calendar.ServiceDate;
import org.onebusaway.gtfs.services.GtfsDao;

/**
 * Describes a feed the data source made: this application publishes it, the source's agency
 * supplies the timetable, and the feed covers the window it was built for.
 *
 * <p>The publisher is the application, not the operator: the operator publishes its timetable
 * through its own booking system, and it is this application that turns that into GTFS. The
 * operator is credited where GTFS credits it, as the agency in {@code agency.txt}.
 *
 * <p>The version has to identify the content, not the moment the feed was built: the same feed
 * always gives the same archive bytes (see {@code GtfsArchive}), and a timestamp would make every
 * archive differ. So it is the window followed by a {@link GtfsFingerprint} of the timetable, e.g.
 * {@code 20261126-20261226-3fa9c1d2e4b5}.
 */
final class FeedInfoFactory {

  private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE;

  /** BCP 47 for a language that cannot be determined. */
  static final String UNDETERMINED = "und";

  private FeedInfoFactory() {
  }

  /**
   * @param feed     the feed the source made, without a description yet
   * @param dateFrom the first day the feed was built for
   * @param dateTo   the last day the feed was built for
   */
  static FeedInfo feedInfo(FeedPublisherConfig publisher, GtfsDao feed, LocalDate dateFrom,
                           LocalDate dateTo) {
    FeedInfo info = new FeedInfo();
    // The library always writes a feed_id column, which GTFS does not define (validators report it
    // as an unknown column, for information only), and numbers it 1 when unset.
    info.setId(publisher.name());
    info.setPublisherName(publisher.name());
    info.setPublisherUrl(publisher.url());
    publisher.contactEmail().ifPresent(info::setContactEmail);
    publisher.contactUrl().ifPresent(info::setContactUrl);
    info.setLang(language(feed));
    info.setStartDate(serviceDate(dateFrom));
    info.setEndDate(serviceDate(dateTo));
    info.setVersion(dateFrom.format(DATE) + "-" + dateTo.format(DATE) + "-"
        + GtfsFingerprint.of(feed));
    return info;
  }

  /**
   * The language the timetable is written in, which is the source's to know: its agency's. When
   * the source names none it is stated as {@value #UNDETERMINED} rather than guessed: GTFS requires
   * the field, and the library refuses to write the feed without it.
   */
  private static String language(GtfsDao feed) {
    return feed.getAllAgencies().stream()
        .map(Agency::getLang)
        .filter(lang -> lang != null && !lang.isBlank())
        .findFirst()
        .orElse(UNDETERMINED);
  }

  private static ServiceDate serviceDate(LocalDate date) {
    return new ServiceDate(date.getYear(), date.getMonthValue(), date.getDayOfMonth());
  }
}

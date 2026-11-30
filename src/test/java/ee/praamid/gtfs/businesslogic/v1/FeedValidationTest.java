package ee.praamid.gtfs.businesslogic.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.datasource.v1.praamid.MockPraamidApi;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mobilitydata.gtfsvalidator.input.CountryCode;
import org.mobilitydata.gtfsvalidator.notice.ResolvedNotice;
import org.mobilitydata.gtfsvalidator.notice.ValidationNotice;
import org.onebusaway.gtfs.model.AgencyAndId;
import org.onebusaway.gtfs.model.Trip;
import org.onebusaway.gtfs.services.GtfsDao;
import org.onebusaway.gtfs.services.GtfsMutableDao;

/**
 * What we publish, judged by the validators the consumers of a feed run themselves.
 *
 * <p>The feed is built through the real {@code PraamidOnlineClient} from the recorded API responses
 * that {@link MockPraamidApi} serves.
 */
@QuarkusTest
@WithTestResource(MockPraamidApi.class)
class FeedValidationTest {

  private static final CountryCode ESTONIA = CountryCode.forStringOrUnknown("EE");
  /** The span of every recorded event in {@code praamid-mock}. */
  private static final LocalDate FROM = LocalDate.of(2026, 11, 12);
  private static final LocalDate TO = LocalDate.of(2026, 12, 12);

  @Inject
  GtfsFeedService service;

  @Test
  void aGeneratedFerryFeedPassesTheOfficialValidators() {
    List<ResolvedNotice<ValidationNotice>> notices = FeedValidation.validate(feed(), ESTONIA, FROM);

    assertEquals(List.of(), errorCodes(notices), "unexpected errors: " + notices);
  }

  /** A check on the check: a feed with a dangling reference has to be caught. */
  @Test
  void reportsATripPointingAtAnUnknownRoute() {
    GtfsDao feed = feed();
    Trip ghost = new Trip();
    ghost.setId(new AgencyAndId("TS", "GHOST"));
    ghost.setRoute(feed.getAllRoutes().iterator().next());
    ghost.setServiceId(new AgencyAndId("TS", "NO-SUCH-DAY"));
    ((GtfsMutableDao) feed).saveEntity(ghost);

    assertTrue(errorCodes(FeedValidation.validate(feed, ESTONIA, FROM))
        .contains("foreign_key_violation"));
  }

  /** The feed as built from the recorded API responses. */
  private GtfsDao feed() {
    return service.buildFeed(FROM, TO);
  }

  private static List<String> errorCodes(List<ResolvedNotice<ValidationNotice>> notices) {
    return notices.stream()
        .filter(ResolvedNotice::isError)
        .map(notice -> notice.getContext().getCode())
        .distinct()
        .toList();
  }
}

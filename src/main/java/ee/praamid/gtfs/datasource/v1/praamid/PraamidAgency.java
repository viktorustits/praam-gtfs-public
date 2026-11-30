package ee.praamid.gtfs.datasource.v1.praamid;

import java.time.ZoneId;
import org.onebusaway.gtfs.model.Agency;
import org.onebusaway.gtfs.model.AgencyAndId;

/**
 * TS Laevad, which runs the Praamid crossings: the only operator the API sells tickets for.
 *
 * <p>The API never describes the operator, since everything it serves is the operator's own, so
 * the agency GTFS insists on is written down here, and every id of the feed is scoped to it.
 */
public final class PraamidAgency {

  /**
   * The clock the timetable is published against: crossing times arrive as instants and go out as
   * the local times riders read.
   */
  public static final ZoneId TIMEZONE = ZoneId.of("Europe/Tallinn");

  public static final Agency PRAAMID = praamid();

  private PraamidAgency() {
  }

  /** Scopes one of the API's own codes to the agency, which every id in the feed is. */
  public static AgencyAndId scoped(String code) {
    return new AgencyAndId(PRAAMID.getId(), code);
  }

  private static Agency praamid() {
    Agency agency = new Agency();
    agency.setId("TS");
    agency.setName("TS Laevad");
    agency.setUrl("https://www.praamid.ee");
    agency.setFareUrl("https://www.praamid.ee/portal");
    agency.setTimezone(TIMEZONE.getId());
    agency.setLang("et");
    agency.setPhone("+3726181310");
    agency.setEmail("info@praamid.ee");
    return agency;
  }
}

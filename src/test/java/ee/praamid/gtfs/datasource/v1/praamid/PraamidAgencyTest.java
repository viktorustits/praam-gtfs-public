package ee.praamid.gtfs.datasource.v1.praamid;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.onebusaway.gtfs.model.Agency;

class PraamidAgencyTest {

  private final Agency agency = PraamidAgency.PRAAMID;

  @Test
  void publishesUnderTsLaevad() {
    assertEquals("TS", agency.getId());
    assertEquals("TS Laevad", agency.getName());
    assertEquals("https://www.praamid.ee", agency.getUrl());
    assertEquals("et", agency.getLang());
  }

  /** The crossing times are converted on the clock the agency publishes. */
  @Test
  void publishesTheTimezoneTheTimesAreConvertedOn() {
    assertEquals("Europe/Tallinn", agency.getTimezone());
    assertEquals(PraamidAgency.TIMEZONE.getId(), agency.getTimezone());
  }

  /** Riders are told how to reach the operator and where to buy a ticket. */
  @Test
  void publishesHowToReachTheOperator() {
    assertEquals("+3726181310", agency.getPhone());
    assertEquals("https://www.praamid.ee/portal", agency.getFareUrl());
    assertEquals("info@praamid.ee", agency.getEmail());
  }
}

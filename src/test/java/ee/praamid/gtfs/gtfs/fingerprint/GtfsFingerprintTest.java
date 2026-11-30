package ee.praamid.gtfs.gtfs.fingerprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.onebusaway.gtfs.impl.GtfsDaoImpl;
import org.onebusaway.gtfs.model.Agency;
import org.onebusaway.gtfs.model.AgencyAndId;
import org.onebusaway.gtfs.model.Stop;

class GtfsFingerprintTest {

  @Test
  void isTwelveHexDigits() {
    assertTrue(GtfsFingerprint.of(feed("Virtsu", "Kuivastu")).matches("[0-9a-f]{12}"));
  }

  @Test
  void givesTheSameRowsTheSameFingerprint() {
    assertEquals(GtfsFingerprint.of(feed("Virtsu", "Kuivastu")),
        GtfsFingerprint.of(feed("Virtsu", "Kuivastu")));
  }

  /** The order rows happen to be held in is not part of the timetable. */
  @Test
  void doesNotDependOnTheOrderOfTheRows() {
    assertEquals(GtfsFingerprint.of(feed("Virtsu", "Kuivastu")),
        GtfsFingerprint.of(feed("Kuivastu", "Virtsu")));
  }

  @Test
  void changesWithAnyValue() {
    GtfsDaoImpl moved = feed("Virtsu", "Kuivastu");
    moved.getAllStops().iterator().next().setLat(58.0);

    assertNotEquals(GtfsFingerprint.of(feed("Virtsu", "Kuivastu")), GtfsFingerprint.of(moved));
  }

  @Test
  void fingerprintsAnEmptyFeed() {
    assertTrue(GtfsFingerprint.of(new GtfsDaoImpl()).matches("[0-9a-f]{12}"));
  }

  private static GtfsDaoImpl feed(String... stopNames) {
    GtfsDaoImpl feed = new GtfsDaoImpl();
    Agency agency = new Agency();
    agency.setId("TS");
    feed.saveEntity(agency);
    for (String name : stopNames) {
      Stop stop = new Stop();
      stop.setId(new AgencyAndId("TS", name));
      stop.setName(name);
      feed.saveEntity(stop);
    }
    return feed;
  }
}

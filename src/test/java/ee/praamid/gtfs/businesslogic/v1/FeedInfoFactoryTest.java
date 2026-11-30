package ee.praamid.gtfs.businesslogic.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.gtfs.archive.GtfsArchive;
import ee.praamid.gtfs.gtfs.fingerprint.GtfsFingerprint;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.onebusaway.gtfs.impl.GtfsDaoImpl;
import org.onebusaway.gtfs.model.Agency;
import org.onebusaway.gtfs.model.FeedInfo;
import org.onebusaway.gtfs.model.calendar.ServiceDate;

class FeedInfoFactoryTest {

  private static final LocalDate FROM = LocalDate.of(2026, 8, 31);
  private static final LocalDate TO = LocalDate.of(2026, 9, 30);

  /** The application publishes the feed; the operator it was made from is only its agency. */
  @Test
  void attributesTheFeedToThisApplicationNotTheSourcesAgency() {
    FeedInfo info = feedInfo(StubFeedPublisherConfig.withoutContact(), feedOf(agency("et")));

    assertEquals("praam-gtfs", info.getPublisherName());
    assertEquals(StubFeedPublisherConfig.URL, info.getPublisherUrl());
  }

  /** The timetable's language is the source's to know: it is the language of its agency. */
  @Test
  void takesTheLanguageFromTheSourcesAgency() {
    assertEquals("et", feedInfo(StubFeedPublisherConfig.withoutContact(), feedOf(agency("et")))
        .getLang());
  }

  /**
   * A source that names no language gets none guessed for it, but "undetermined": the field is
   * required, and the library will not write a feed without it.
   */
  @Test
  void statesTheLanguageAsUndeterminedWhenTheSourceNamesNone() {
    assertEquals("und",
        feedInfo(StubFeedPublisherConfig.withoutContact(), feedOf(agency(null))).getLang());
    assertEquals("und",
        feedInfo(StubFeedPublisherConfig.withoutContact(), new GtfsDaoImpl()).getLang());
  }

  @Test
  void coversExactlyTheWindowBuiltBothEndsInclusive() {
    FeedInfo info = feedInfo(StubFeedPublisherConfig.withoutContact(), feedOf(agency("et")));

    assertEquals(new ServiceDate(2026, 8, 31), info.getStartDate());
    assertEquals(new ServiceDate(2026, 9, 30), info.getEndDate());
  }

  /** The window first, so feeds can be told apart at a glance; then what the timetable holds. */
  @Test
  void versionsTheFeedByItsWindowAndTheFingerprintOfItsTimetable() {
    GtfsDaoImpl feed = feedOf(agency("et"));

    assertEquals("20260831-20260930-" + GtfsFingerprint.of(feed),
        feedInfo(StubFeedPublisherConfig.withoutContact(), feed).getVersion());
  }

  @Test
  void statesAContactOnlyWhenOneIsConfigured() {
    FeedInfo without = feedInfo(StubFeedPublisherConfig.withoutContact(), feedOf(agency("et")));
    FeedInfo with = feedInfo(
        StubFeedPublisherConfig.withContact("gtfs@example.org", "https://example.org/issues"),
        feedOf(agency("et")));

    assertNull(without.getContactEmail());
    assertNull(without.getContactUrl());
    assertEquals("gtfs@example.org", with.getContactEmail());
    assertEquals("https://example.org/issues", with.getContactUrl());
  }

  @Test
  void identifiesTheDescriptionByThePublishersName() {
    assertTrue(feedInfo(StubFeedPublisherConfig.withoutContact(), feedOf(agency("et")))
        .getId().equals("praam-gtfs"));
  }

  /** What the service hands out has to be writable, even for a source that says little. */
  @Test
  void describesAFeedTheLibraryCanWriteEvenForAnEmptySource() {
    GtfsDaoImpl feed = new GtfsDaoImpl();
    feed.saveEntity(feedInfo(StubFeedPublisherConfig.withoutContact(), feed));

    assertTrue(GtfsArchive.toZipBytes(feed).length > 0);
  }

  private static FeedInfo feedInfo(FeedPublisherConfig publisher, GtfsDaoImpl feed) {
    return FeedInfoFactory.feedInfo(publisher, feed, FROM, TO);
  }

  private static GtfsDaoImpl feedOf(Agency agency) {
    GtfsDaoImpl feed = new GtfsDaoImpl();
    feed.saveEntity(agency);
    return feed;
  }

  private static Agency agency(String lang) {
    Agency agency = new Agency();
    agency.setId("TS");
    agency.setName("TS Laevad");
    agency.setLang(lang);
    return agency;
  }
}

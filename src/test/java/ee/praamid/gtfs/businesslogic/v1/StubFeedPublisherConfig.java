package ee.praamid.gtfs.businesslogic.v1;

import java.util.Optional;

/** {@link FeedPublisherConfig} with fixed values, for tests that build the service by hand. */
record StubFeedPublisherConfig(String name, String url, Optional<String> contactEmail,
                               Optional<String> contactUrl) implements FeedPublisherConfig {

  static final String NAME = "praam-gtfs";
  static final String URL = "https://example.org/praam-gtfs";

  /** The application under its own name, with no contact set. */
  static StubFeedPublisherConfig withoutContact() {
    return new StubFeedPublisherConfig(NAME, URL, Optional.empty(), Optional.empty());
  }

  static StubFeedPublisherConfig withContact(String email, String url) {
    return new StubFeedPublisherConfig(NAME, URL, Optional.of(email), Optional.of(url));
  }
}

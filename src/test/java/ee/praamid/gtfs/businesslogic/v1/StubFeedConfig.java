package ee.praamid.gtfs.businesslogic.v1;

import java.time.Duration;

/** {@link FeedConfig} with fixed values, for tests that build the service by hand. */
record StubFeedConfig(int days, Duration cacheDuration) implements FeedConfig {
}

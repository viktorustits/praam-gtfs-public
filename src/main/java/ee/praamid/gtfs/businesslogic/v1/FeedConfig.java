package ee.praamid.gtfs.businesslogic.v1;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import java.time.Duration;

/** The {@code feed.*} settings: what the published feed covers. */
@ConfigMapping(prefix = "feed")
public interface FeedConfig {

  /** How many days after today the feed runs to; today is always included, so the feed covers one more. */
  @WithDefault("30")
  int days();

  /**
   * How long an archive, once built, is served from the cache. It reaches Quarkus through property
   * expansion in {@code application.properties} (the expiry of the {@code feed-archive} cache), since
   * the cache does not take it programmatically; it is declared here so that a missing or malformed
   * value fails at startup rather than on the first request.
   */
  Duration cacheDuration();
}

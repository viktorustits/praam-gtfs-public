package ee.praamid.gtfs.businesslogic.v1;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import java.util.Optional;

/**
 * The {@code feed.publisher.*} settings: who publishes the feed, as {@code feed_info.txt} states
 * it. The publisher is this application, whoever runs it; the timetable's own source is the agency
 * the data source names in {@code agency.txt}.
 */
@ConfigMapping(prefix = "feed.publisher")
public interface FeedPublisherConfig {

  /** {@code feed_publisher_name}. */
  @WithDefault("praam-gtfs")
  String name();

  /** {@code feed_publisher_url}: where to find out about the application that publishes it. */
  String url();

  /** {@code feed_contact_email}: where to report a problem with the feed; none if not set. */
  Optional<String> contactEmail();

  /** {@code feed_contact_url}: where to report a problem with the feed; none if not set. */
  Optional<String> contactUrl();
}

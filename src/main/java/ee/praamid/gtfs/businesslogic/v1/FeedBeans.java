package ee.praamid.gtfs.businesslogic.v1;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;

/**
 * The plain values the feed is built from, made injectable so a test can put others in their place.
 */
@ApplicationScoped
public class FeedBeans {

  /** The clock "today" is read from. Its zone does not matter: the feed reads it in the agency's. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }
}

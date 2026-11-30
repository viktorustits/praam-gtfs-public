package ee.praamid.gtfs.businesslogic.v1;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import ee.praamid.gtfs.datasource.v1.praamid.MockPraamidApi;
import ee.praamid.gtfs.datasource.v1.praamid.PraamidAgency;
import io.quarkus.cache.Cache;
import io.quarkus.cache.CacheName;
import io.quarkus.test.common.ResourceArg;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The archive cache, which only the container provides (so {@link GtfsFeedServiceTest} cannot
 * see it): within {@code feed.cache-duration} the current archive is the one already built, and a
 * new window is never answered with another window's archive.
 *
 * <p>The archive is a fresh array each time it is built, so the very same array coming back is
 * what tells that nothing was built.
 */
@QuarkusTest
@WithTestResource(value = MockPraamidApi.class,
    initArgs = @ResourceArg(name = MockPraamidApi.STARTING_TODAY, value = "true"))
class GtfsFeedServiceCacheTest {

  @Inject
  GtfsFeedService service;
  @Inject
  FeedConfig config;
  @Inject
  @CacheName(GtfsFeedService.ARCHIVE_CACHE)
  Cache cache;

  @BeforeEach
  void emptyTheCache() {
    cache.invalidateAll().await().indefinitely();
  }

  @Test
  void answersWithTheArchiveAlreadyBuiltWithinTheCacheDuration() {
    byte[] first = service.currentArchive();

    assertSame(first, service.currentArchive());
  }

  /** The cache is keyed by the window, so tomorrow's feed is built afresh, not served from today's. */
  @Test
  void keysTheCacheByTheWindow() {
    LocalDate today = LocalDate.now(PraamidAgency.TIMEZONE);
    byte[] current = service.currentArchive();

    assertSame(current, service.archive(today, today.plusDays(config.days())));
    assertNotSame(current, service.archive(today.plusDays(1), today.plusDays(config.days() + 1)));
  }
}

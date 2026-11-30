package ee.praamid.gtfs.datasource.v1.praamid.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** PraamidClientConfig picks up the values in src/test/resources/application.properties. */
@QuarkusTest
class ConfigurationTest {

  @Inject
  PraamidClientConfig configuration;

  @Test
  void bindsCacheDuration() {
    assertEquals(Duration.ofSeconds(10), configuration.cacheDuration());
  }
}

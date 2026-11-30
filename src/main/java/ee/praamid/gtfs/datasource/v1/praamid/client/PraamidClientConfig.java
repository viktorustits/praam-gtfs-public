package ee.praamid.gtfs.datasource.v1.praamid.client;

import io.quarkus.arc.Unremovable;
import io.quarkus.runtime.configuration.MemorySize;
import io.smallrye.config.ConfigMapping;
import java.net.URI;
import java.time.Duration;

/**
 * The {@code praamid-client.*} settings.
 *
 * <p>{@link #baseUrl()} and {@link #cacheDuration()} reach Quarkus through property expansion in
 * {@code application.properties} (the REST client url and the cache expiry), since neither the
 * client nor the cache takes them programmatically; they are declared here so that a missing or
 * malformed value fails at startup rather than on the first request.
 *
 * <p>{@link Unremovable} because no bean injects this mapping: {@link ClientBuilderListener} looks
 * it up through {@code SmallRyeConfig.getConfigMapping}, and Quarkus only registers mappings that
 * are injected somewhere or marked unremovable (otherwise SRCFG00027 "Could not find a mapping").
 */
@Unremovable
@ConfigMapping(prefix = PraamidClientConfig.PREFIX)
public interface PraamidClientConfig {
  String PREFIX = "praamid-client";

  URI baseUrl();

  Duration cacheDuration();

  MemorySize maxHeaderSize();
}

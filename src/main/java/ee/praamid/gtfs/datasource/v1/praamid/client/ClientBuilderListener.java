package ee.praamid.gtfs.datasource.v1.praamid.client;

import io.quarkus.runtime.annotations.RegisterForReflection;
import io.smallrye.config.SmallRyeConfig;
import org.eclipse.microprofile.config.ConfigProvider;
import org.eclipse.microprofile.rest.client.RestClientBuilder;
import org.eclipse.microprofile.rest.client.spi.RestClientBuilderListener;
import org.jboss.resteasy.reactive.client.api.QuarkusRestClientProperties;

/**
 * Raises the response header limit of the REST client to {@code praamid-client.max-header-size}.
 *
 * <p>praamid.ee sends its content security policy three times over (as {@code
 * content-security-policy}, {@code x-content-security-policy} and {@code x-webkit-csp}), about
 * 3.3 KB each, so its headers come to over 11 KB, and the Vert.x default of 8 KB fails every call
 * with "HTTP header is larger than 8192 bytes". The limit is only settable as a client property,
 * not through {@code quarkus.rest-client.*} config, so it is put on the builder here.
 *
 * <p>Registered through {@code META-INF/services}, so it applies to <em>every</em> REST client
 * builder, not only Praamid's. That is harmless while {@link PraamidOnlineClient} is the only
 * client; scope it to that client if another one is ever added.
 *
 * <p>A native executable does not pick up the application's own {@code META-INF/services} files:
 * Quarkus turns off GraalVM's automatic service registration. The services file is therefore
 * included as a native resource ({@code quarkus.native.resources.includes}) and this class
 * registered for reflection, so that {@code ServiceLoader} can find and create it there too.
 */
@RegisterForReflection
public class ClientBuilderListener implements RestClientBuilderListener {

  @Override
  public void onNewBuilder(RestClientBuilder builder) {
    PraamidClientConfig config = ConfigProvider.getConfig().unwrap(SmallRyeConfig.class)
        .getConfigMapping(PraamidClientConfig.class);
    builder.property(QuarkusRestClientProperties.MAX_HEADER_SIZE,
        config.maxHeaderSize().asIntValue());
  }
}

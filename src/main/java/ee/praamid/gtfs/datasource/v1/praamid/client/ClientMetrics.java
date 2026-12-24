package ee.praamid.gtfs.datasource.v1.praamid.client;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.common.AttributesBuilder;
import io.opentelemetry.api.metrics.DoubleHistogram;
import io.opentelemetry.api.metrics.Meter;
import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.WebApplicationException;
import java.lang.reflect.Method;
import java.util.List;

/**
 * How the application uses the Praamid API, as the OpenTelemetry histogram
 * {@value #REQUEST_DURATION}: one entry per request sent, with its duration, the endpoint, and
 * the HTTP status or why it failed. Its count is the number of requests.
 *
 * <p>Runs inside the client's {@code @CacheResult} (priority 2, this one
 * {@link Interceptor.Priority#APPLICATION}), so only the requests that actually go to the API are
 * recorded: an answer from the cache is not a request.
 *
 * <p>Attributes, named as in OpenTelemetry's semantic conventions for HTTP clients:
 * {@code url.template} ({@code /events}, {@code /directions}); on a failed request only,
 * {@code error.type}: the status code when the API answered with an error (also given as
 * {@code http.response.status_code}), the exception's class when there was no answer (a timeout, a
 * refused connection). A request without {@code error.type} succeeded; the client returns only the
 * body, so its status is not known.
 */
@Metered
@Interceptor
@Priority(Interceptor.Priority.APPLICATION)
public class ClientMetrics {

  static final String REQUEST_DURATION = "praamid.client.request.duration";
  static final AttributeKey<String> URL_TEMPLATE = AttributeKey.stringKey("url.template");
  static final AttributeKey<Long> STATUS_CODE = AttributeKey.longKey("http.response.status_code");
  static final AttributeKey<String> ERROR_TYPE = AttributeKey.stringKey("error.type");

  /** Upper bounds, in seconds: from a quick answer to the client's timeouts. */
  private static final List<Double> BUCKETS =
      List.of(0.05, 0.1, 0.25, 0.5, 1.0, 2.5, 5.0, 10.0, 30.0, 60.0);

  private final DoubleHistogram requestDuration;

  @Inject
  public ClientMetrics(Meter meter) {
    requestDuration = meter.histogramBuilder(REQUEST_DURATION)
        .setDescription("Duration of requests to the Praamid API")
        .setUnit("s")
        .setExplicitBucketBoundariesAdvice(BUCKETS)
        .build();
  }

  /** Makes the request and records it; its outcome is unchanged. */
  @AroundInvoke
  Object record(InvocationContext context) throws Exception {
    AttributesBuilder attributes = Attributes.builder().put(URL_TEMPLATE, urlTemplate(context.getMethod()));
    long start = System.nanoTime();
    try {
      return context.proceed();
    } catch (WebApplicationException e) {
      int status = e.getResponse().getStatus();
      attributes.put(STATUS_CODE, (long) status).put(ERROR_TYPE, Integer.toString(status));
      throw e;
    } catch (Exception e) {
      attributes.put(ERROR_TYPE, e.getClass().getName());
      throw e;
    } finally {
      requestDuration.record((System.nanoTime() - start) / 1e9, attributes.build());
    }
  }

  /**
   * The {@code @Path} of {@code method} as {@link PraamidOnlineClient} declares it: the method
   * intercepted is the generated client's, which does not carry the annotation. The method's name
   * if it has none.
   */
  private static String urlTemplate(Method method) {
    try {
      Path path = PraamidOnlineClient.class.getMethod(method.getName(), method.getParameterTypes())
          .getAnnotation(Path.class);
      return path == null ? method.getName() : path.value();
    } catch (NoSuchMethodException e) {
      return method.getName();
    }
  }
}

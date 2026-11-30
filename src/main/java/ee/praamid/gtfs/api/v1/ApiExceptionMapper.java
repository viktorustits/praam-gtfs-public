package ee.praamid.gtfs.api.v1;

import ee.praamid.gtfs.logging.ApiException;
import ee.praamid.gtfs.logging.ApplicationError;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

/**
 * Answers an {@link ApiException} with its error's HTTP status, saying what went wrong.
 *
 * <p>A server error is logged, as ours or upstream's to look into; a client error is the caller's,
 * and is only answered.
 */
@Provider
public class ApiExceptionMapper implements ExceptionMapper<ApiException> {

  private static final Logger LOG = Logger.getLogger(ApiExceptionMapper.class);

  @Override
  public Response toResponse(ApiException exception) {
    int status = exception.getError().getStatus();
    if (status >= 500) {
      LOG.warnf(exception, ApplicationError.API_ERROR_ANSWERED.getMessage(), status);
    }
    return Response.status(status)
        .type(MediaType.TEXT_PLAIN_TYPE)
        .entity(exception.getMessage())
        .build();
  }
}

package ee.praamid.gtfs.api.v1;

import ee.praamid.gtfs.logging.ApplicationError;
import ee.praamid.gtfs.logging.ApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

/**
 * Answers {@code 500 Internal Server Error} for an {@link ApplicationException} that reached the
 * API, logging it as an unhandled error: a request is meant to be answered with an
 * {@link ee.praamid.gtfs.logging.ApiException}, so one getting this far is a bug. The answer names
 * the error's code, but nothing of its internals.
 */
@Provider
public class ApplicationExceptionMapper implements ExceptionMapper<ApplicationException> {

  private static final Logger LOG = Logger.getLogger(ApplicationExceptionMapper.class);

  @Override
  public Response toResponse(ApplicationException exception) {
    LOG.errorf(exception, ApplicationError.UNHANDLED_ERROR.getMessage());
    return Response.serverError()
        .type(MediaType.TEXT_PLAIN_TYPE)
        .entity("[" + exception.getError().getCode() + "] Internal error")
        .build();
  }
}

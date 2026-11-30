package ee.praamid.gtfs.logging;

import java.util.Arrays;
import lombok.Getter;

/**
 * An {@link ApplicationError} thrown: made by {@link ApplicationError#withArgs}, its message is the
 * error's code and its message filled in with the arguments, such as
 * {@code [GTFS-102] Could not save gtfs.zip to /data}.
 */
@Getter
public class ApplicationException extends RuntimeException {

  private final ApplicationError error;

  ApplicationException(ApplicationError error, Object... args) {
    super(message(error.getCode(), error.getMessage(), args), cause(args));
    this.error = error;
  }

  /** {@code [code] format}, filled in with {@code args} but for a trailing {@link Throwable}. */
  static String message(String code, String format, Object[] args) {
    Object[] formatArgs = cause(args) == null ? args : Arrays.copyOf(args, args.length - 1);
    return "[" + code + "] " + format.formatted(formatArgs);
  }

  /** The last argument, when it is a {@link Throwable}: the cause, not something to format. */
  static Throwable cause(Object[] args) {
    return args.length > 0 && args[args.length - 1] instanceof Throwable cause ? cause : null;
  }
}

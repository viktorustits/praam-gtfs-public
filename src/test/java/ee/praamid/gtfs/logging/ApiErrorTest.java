package ee.praamid.gtfs.logging;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ApiErrorTest {

  /** One code is one error, whichever of the two enums it is in. */
  @Test
  void codesAreUniqueAcrossBothEnums() {
    List<String> codes = Stream.concat(
        Arrays.stream(ApiError.values()).map(ApiError::getCode),
        Arrays.stream(ApplicationError.values()).map(ApplicationError::getCode)).toList();

    assertEquals(codes.size(), codes.stream().distinct().count(), codes.toString());
  }

  @ParameterizedTest
  @EnumSource(ApiError.class)
  void codeFollowsTheScheme(ApiError error) {
    assertTrue(error.getCode().matches("GTFS-\\d{3}"), error.getCode());
  }

  /** Only an error status: a request answered with an ApiError has failed. */
  @ParameterizedTest
  @EnumSource(ApiError.class)
  void statusIsAnHttpErrorStatus(ApiError error) {
    assertTrue(error.getStatus() >= 400 && error.getStatus() <= 599, error + ": " + error.getStatus());
  }

  @ParameterizedTest
  @EnumSource(ApiError.class)
  void messageIsAValidFormat(ApiError error) {
    Object[] args = new Object[10];
    Arrays.fill(args, 1L);
    assertDoesNotThrow(() -> error.getMessage().formatted(args));
  }

  @Test
  void withArgsFillsTheMessageInAndTakesATrailingThrowableAsTheCause() {
    IOException cause = new IOException("refused");

    ApiException exception = ApiError.FEED_SOURCE_UNAVAILABLE.withArgs("refused", cause);

    assertSame(ApiError.FEED_SOURCE_UNAVAILABLE, exception.getError());
    assertEquals("[GTFS-003] The timetable source is unavailable: refused", exception.getMessage());
    assertSame(cause, exception.getCause());
  }
}

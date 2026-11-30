package ee.praamid.gtfs.logging;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ApplicationErrorTest {

  @Test
  void codesAreUnique() {
    Set<String> codes = Arrays.stream(ApplicationError.values())
        .map(ApplicationError::getCode)
        .collect(Collectors.toSet());
    assertEquals(ApplicationError.values().length, codes.size());
  }

  @ParameterizedTest
  @EnumSource(ApplicationError.class)
  void codeFollowsTheScheme(ApplicationError error) {
    assertTrue(error.getCode().matches("GTFS-\\d{3}"), error.getCode());
  }

  /** A malformed format would only show up when the message is logged, in production. */
  @ParameterizedTest
  @EnumSource(ApplicationError.class)
  void messageIsAValidFormat(ApplicationError error) {
    Object[] args = new Object[10];
    Arrays.fill(args, 1L);
    assertDoesNotThrow(() -> error.getMessage().formatted(args));
  }
}

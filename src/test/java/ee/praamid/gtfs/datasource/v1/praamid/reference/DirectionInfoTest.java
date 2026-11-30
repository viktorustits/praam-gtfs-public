package ee.praamid.gtfs.datasource.v1.praamid.reference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DirectionInfoTest {

  @Test
  void isKeyedByTheApiCode() {
    assertEquals(Optional.of(DirectionInfo.RH), DirectionInfo.byCode("RH"));
    assertEquals("RH", DirectionInfo.RH.code());
  }

  /** The API's casing is not something we control, so a lookup must not depend on it. */
  @Test
  void looksUpRegardlessOfCase() {
    assertEquals(Optional.of(DirectionInfo.VK), DirectionInfo.byCode("vk"));
  }

  @Test
  void hasNoEntryForAnUnknownOrMissingCode() {
    assertEquals(Optional.empty(), DirectionInfo.byCode("XY"));
    assertEquals(Optional.empty(), DirectionInfo.byCode(""));
    assertEquals(Optional.empty(), DirectionInfo.byCode(null));
  }

  /**
   * GTFS wants six hex digits, in either case, with no leading {@code #}; anything else is rejected
   * by validators.
   */
  @Test
  void writesColoursAsGtfsDoes() {
    for (DirectionInfo direction : DirectionInfo.values()) {
      assertTrue(direction.color().matches("[0-9A-Fa-f]{6}"), direction + " color");
      assertTrue(direction.textColor().matches("[0-9A-Fa-f]{6}"), direction + " textColor");
    }
  }

  /** Both ways across the same water are one line to a rider. */
  @Test
  void colorsBothWaysOfACrossingAlike() {
    assertEquals(DirectionInfo.VK.color(), DirectionInfo.KV.color());
    assertEquals(DirectionInfo.RH.color(), DirectionInfo.HR.color());
  }

  @Test
  void sortsInDeclarationOrderFromOne() {
    assertEquals(List.of(1, 2, 3, 4),
        Arrays.stream(DirectionInfo.values()).map(DirectionInfo::sortOrder).toList());
  }
}

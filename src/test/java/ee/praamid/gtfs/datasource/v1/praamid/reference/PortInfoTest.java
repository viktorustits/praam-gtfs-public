package ee.praamid.gtfs.datasource.v1.praamid.reference;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class PortInfoTest {

  @Test
  void isKeyedByTheApiCode() {
    assertEquals(Optional.of(PortInfo.R), PortInfo.byCode("R"));
    assertEquals("R", PortInfo.R.code());
  }

  /** The API's casing is not something we control, so a lookup must not depend on it. */
  @Test
  void looksUpRegardlessOfCase() {
    assertEquals(Optional.of(PortInfo.H), PortInfo.byCode("h"));
  }

  /** Ids, codes and positions are the national stop registry's, as the official feed has them. */
  @Test
  void carriesTheRegistryIdCodeAndPositionOfEachPort() {
    assertEquals("133858", PortInfo.H.stopId());
    assertEquals("3700997-1", PortInfo.H.stopCode());
    assertEquals(58.8660539, PortInfo.H.latitude());
    assertEquals(23.0461342, PortInfo.H.longitude());
    assertEquals("93023", PortInfo.R.stopId());
    assertEquals("5700999-1", PortInfo.R.stopCode());
    assertEquals("29238", PortInfo.K.stopId());
    assertEquals("7400916-1", PortInfo.K.stopCode());
    assertEquals("93025", PortInfo.V.stopId());
    assertEquals("5700997-1", PortInfo.V.stopCode());
  }

  @Test
  void hasNoEntryForAnUnknownOrMissingCode() {
    assertEquals(Optional.empty(), PortInfo.byCode("X"));
    assertEquals(Optional.empty(), PortInfo.byCode(""));
    assertEquals(Optional.empty(), PortInfo.byCode(null));
  }
}

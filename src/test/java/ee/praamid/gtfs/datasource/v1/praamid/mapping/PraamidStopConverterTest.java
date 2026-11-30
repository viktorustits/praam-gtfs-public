package ee.praamid.gtfs.datasource.v1.praamid.mapping;

import ee.praamid.gtfs.datasource.v1.praamid.PraamidDataSourceData;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.noSailings;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.direction;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.port;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ee.praamid.gtfs.datasource.v1.praamid.reference.PortInfo;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Port;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.onebusaway.gtfs.model.Stop;

class PraamidStopConverterTest {

  private static final LocalDate DATE = LocalDate.of(2026, 8, 31);

  private static final Direction ROHUKULA_HELTERMAA =
      direction("RH", "Rohuküla-Heltermaa", port("R", "Rohuküla"), port("H", "Heltermaa"));
  private static final Direction HELTERMAA_ROHUKULA =
      direction("HR", "Heltermaa-Rohuküla", port("H", "Heltermaa"), port("R", "Rohuküla"));

  /** Two directions between the same two ports make two stops, not four, in the order first met. */
  @Test
  void makesOneStopPerPortCodeInTheOrderFirstMet() {
    List<Stop> stops = convert(noSailings(DATE, ROHUKULA_HELTERMAA, HELTERMAA_ROHUKULA));

    assertEquals(List.of(PortInfo.R.stopId(), PortInfo.H.stopId()),
        stops.stream().map(stop -> stop.getId().getId()).toList());
  }

  /**
   * A known port is identified as the national stop registry identifies it, as in the official
   * TS Laevad feed, so the two feeds' stops can be matched.
   */
  @Test
  void identifiesAKnownPortByItsRegistryIdAndCodeUnderTheAgency() {
    Stop stop = stopOf(port("R", "Rohukula"));

    assertEquals("93023", stop.getId().getId());
    assertEquals("5700999-1", stop.getCode());
    assertEquals("TS", stop.getId().getAgencyId());
    assertEquals("Rohukula", stop.getName());
  }

  /** The registry has no id for a port the table does not know, so the API's code stands in. */
  @Test
  void keysAnUnknownPortByItsApiCodeWithoutAStopCode() {
    Stop stop = stopOf(port("X", "Somewhere new"));

    assertEquals("X", stop.getId().getId());
    assertNull(stop.getCode());
  }

  /** The map is keyed by the API code that directions refer to, whatever the stop's own id. */
  @Test
  void keysTheStopsByApiPortCodeNotByStopId() {
    assertEquals(List.of("R", "H"), List.copyOf(PraamidStopConverter.stopsByPortCode(
        noSailings(DATE, ROHUKULA_HELTERMAA)).keySet()));
  }

  /**
   * Coordinates are required by the specification and absent from the API, so they come from the
   * hardcoded port table.
   */
  @Test
  void takesStopCoordinatesFromTheHardcodedPortTable() {
    Stop stop = stopOf(port("R", "Rohukula"));

    assertEquals(PortInfo.R.latitude(), stop.getLat());
    assertEquals(PortInfo.R.longitude(), stop.getLon());
  }

  /**
   * A port the table has never heard of goes out without coordinates, for the validator to report.
   * Dropping it at a plausible-looking position would hide the fact that we do not know where it
   * is.
   */
  @Test
  void leavesCoordinatesUnsetForAnUnknownPort() {
    Stop stop = stopOf(port("X", "Somewhere new"));

    assertFalse(stop.isLatSet());
    assertFalse(stop.isLonSet());
  }

  /** Hardcoding fills gaps; it never overrules a value the live API gave us. */
  @Test
  void keepsTheApiSpellingOfAPortName() {
    assertEquals("Rohukula", stopOf(port("R", "Rohukula")).getName());
  }

  @Test
  void fallsBackToTheHardcodedPortNameWhenTheApiHasNone() {
    assertEquals(PortInfo.R.portName(), stopOf(port("R", null)).getName());
  }

  @Test
  void fallsBackToTheHardcodedPortNameWhenTheApiNameIsBlank() {
    assertEquals(PortInfo.K.portName(), stopOf(port("K", "  ")).getName());
  }

  @Test
  void describesAStopWithTheHardcodedPortName() {
    assertEquals(PortInfo.K.portName(), stopOf(port("K", "Kuivastu")).getDesc());
  }

  @Test
  void leavesDescriptionUnsetForAnUnknownPort() {
    assertNull(stopOf(port("X", "Somewhere new")).getDesc());
  }

  /** A known port is a step-free boarding point; an unknown one is not claimed to be anything. */
  @Test
  void marksAKnownPortAsAStepFreeBoardingPoint() {
    Stop stop = stopOf(port("V", "Virtsu"));

    assertEquals(0, stop.getLocationType());
    assertEquals(1, stop.getWheelchairBoarding());
  }

  /** The port table fills what it knows and touches nothing else. */
  @Test
  void leavesFieldsThePortTableDoesNotKnowAlone() {
    Stop stop = stopOf(port("K", "Kuivastu"));

    assertNull(stop.getUrl());
    assertNull(stop.getTimezone());
    assertNull(stop.getParentStation());
  }

  @Test
  void handsOutAListThatCannotBeChanged() {
    List<Stop> stops = convert(noSailings(DATE, ROHUKULA_HELTERMAA));

    assertThrows(UnsupportedOperationException.class, stops::clear);
  }

  /** The stop made of a port, as the near port of a direction of its own. */
  private Stop stopOf(Port port) {
    return convert(noSailings(DATE, direction("??", null, port, port("Z", "Elsewhere")))).get(0);
  }

  /** Converts as {@link PraamidFeedConverter} does, with what this kind of entity needs. */
  private static List<Stop> convert(PraamidDataSourceData data) {
    return List.copyOf(PraamidStopConverter.stopsByPortCode(data).values());
  }
}

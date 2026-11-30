package ee.praamid.gtfs.datasource.v1.praamid;

import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.data;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.direction;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.event;
import static ee.praamid.gtfs.datasource.v1.praamid.PraamidData.port;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ee.praamid.gtfs.datasource.v1.praamid.dto.Direction;
import ee.praamid.gtfs.datasource.v1.praamid.dto.Event;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** What the source loaded, kept as the API answered it. */
class PraamidDataSourceDataTest {

  private static final LocalDate DATE = LocalDate.of(2026, 8, 31);

  private static final Direction ROHUKULA_HELTERMAA = direction("RH", "Rohuküla-Heltermaa",
      port("R", "Rohuküla"), port("H", "Heltermaa"));
  private static final Direction HELTERMAA_ROHUKULA = direction("HR", "Heltermaa-Rohuküla",
      port("H", "Heltermaa"), port("R", "Rohuküla"));

  @Test
  void keepsTheDirectionsInTheOrderGiven() {
    Map<Direction, List<Event>> loaded = new LinkedHashMap<>();
    loaded.put(HELTERMAA_ROHUKULA, List.of());
    loaded.put(ROHUKULA_HELTERMAA, List.of());

    PraamidDataSourceData data = data(DATE, DATE, loaded);

    assertEquals(List.of(HELTERMAA_ROHUKULA, ROHUKULA_HELTERMAA),
        List.copyOf(data.eventsByDirection().keySet()));
  }

  /** Changing what was handed in afterwards does not change what was loaded. */
  @Test
  void keepsACopyOfWhatItWasGiven() {
    List<Event> events = new ArrayList<>();
    Map<Direction, List<Event>> loaded = new LinkedHashMap<>();
    loaded.put(ROHUKULA_HELTERMAA, events);

    PraamidDataSourceData data = data(DATE, DATE, loaded);
    events.add(event("RH-0730", DATE, LocalTime.of(7, 30), LocalTime.of(8, 5)));
    loaded.put(HELTERMAA_ROHUKULA, List.of());

    assertEquals(Map.of(ROHUKULA_HELTERMAA, List.of()), data.eventsByDirection());
  }

  @Test
  void handsOutDataThatCannotBeChanged() {
    PraamidDataSourceData data = data(DATE, DATE,
        Map.of(ROHUKULA_HELTERMAA, List.of(event("RH-0730", DATE, LocalTime.of(7, 30), LocalTime.of(8, 5)))));

    assertThrows(UnsupportedOperationException.class, () -> data.eventsByDirection().clear());
    assertThrows(UnsupportedOperationException.class,
        () -> data.eventsByDirection().get(ROHUKULA_HELTERMAA).clear());
  }
}

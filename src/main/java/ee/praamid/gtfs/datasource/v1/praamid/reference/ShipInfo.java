package ee.praamid.gtfs.datasource.v1.praamid.reference;

import java.util.Arrays;
import java.util.Optional;

/**
 * The vessels working the crossings, named as the operator names them.
 *
 * <p>The API reports a vessel by code alone, and the code is what this constant is called.
 */
public enum ShipInfo {

  TO("Tõll"),
  PI("Piret"),
  LE("Leiger"),
  TI("Tiiu"),
  RE("Regula");

  private final String shipName;

  ShipInfo(String shipName) {
    this.shipName = shipName;
  }

  public String code() {
    return name();
  }

  public String shipName() {
    return shipName;
  }

  public static Optional<ShipInfo> byCode(String code) {
    if (code == null) {
      return Optional.empty();
    }
    return Arrays.stream(values())
        .filter(ship -> ship.code().equalsIgnoreCase(code))
        .findFirst();
  }
}

package ee.praamid.gtfs.datasource.v1.praamid.reference;

import java.util.Arrays;
import java.util.Optional;

/**
 * The ports Praamid serves, carrying what the API's {@code Port} leaves out.
 *
 * <p>The constant name is the port's code in the API, so the two never drift apart.
 *
 * <p>Plain data: putting it on a GTFS stop is the business of {@code source.praamid.mapping}.
 *
 * <p>The stop id, stop code and coordinates are those of the national stop registry, as the
 * official TS Laevad GTFS feed (Regionaal- ja Põllumajandusministeerium) publishes them, so that our
 * stops can be matched with that feed and with the other Estonian feeds built on the same registry.
 * Coordinates are WGS 84 decimal degrees, quoted at the precision the registry gives.
 */
public enum PortInfo {

  H("Heltermaa sadam", "133858", "3700997-1", 58.8660539, 23.0461342),
  R("Rohuküla sadam", "93023", "5700999-1", 58.9047595, 23.4250425),
  K("Kuivastu sadam", "29238", "7400916-1", 58.5731054, 23.3940594),
  V("Virtsu sadam", "93025", "5700997-1", 58.5749993, 23.5084146);

  private final String portName;
  private final String stopId;
  private final String stopCode;
  private final double latitude;
  private final double longitude;

  PortInfo(String portName, String stopId, String stopCode, double latitude, double longitude) {
    this.portName = portName;
    this.stopId = stopId;
    this.stopCode = stopCode;
    this.latitude = latitude;
    this.longitude = longitude;
  }

  /** The port's code in the API, which is this constant's own name. */
  public String code() {
    return name();
  }

  /** The port's Estonian name, spelled as the operator spells it. */
  public String portName() {
    return portName;
  }

  /** The port's id in the national stop registry, which the official feed uses as {@code stop_id}. */
  public String stopId() {
    return stopId;
  }

  /** The port's code in the national stop registry, the official feed's {@code stop_code}. */
  public String stopCode() {
    return stopCode;
  }

  public double latitude() {
    return latitude;
  }

  public double longitude() {
    return longitude;
  }

  /**
   * The port with the given API code, or empty for a code this table has never heard of.
   *
   * <p>A blank or unknown code is not an error here: it means a stop goes out without coordinates,
   * which a validator reports, and which is a truer description of what we know than a guessed
   * position would be.
   */
  public static Optional<PortInfo> byCode(String code) {
    if (code == null) {
      return Optional.empty();
    }
    return Arrays.stream(values())
        .filter(port -> port.code().equalsIgnoreCase(code))
        .findFirst();
  }
}

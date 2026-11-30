package ee.praamid.gtfs.datasource.v1.praamid.reference;

import java.util.Arrays;
import java.util.Optional;

/**
 * The directions Praamid runs, carrying what the API's {@code Direction} leaves out.
 *
 * <p>The constant name is the direction's code in the API, so the two never drift apart.
 *
 * <p>Plain data: putting it on a GTFS route is the business of {@code source.praamid.mapping}.
 *
 * <p>Both ways across the same water share a colour, so a rider reading a map or a departure board
 * sees one line per crossing. Colours are six hex digits without the leading {@code #}, as GTFS
 * writes them, and each text colour is chosen to stay legible on its background.
 *
 * <p>The constants are declared in the order routes are meant to be listed in, which is the order
 * the API lists them in too: the Saaremaa crossing first, each crossing outbound from the mainland
 * before the way back.
 */
public enum DirectionInfo {

  VK("Parvlaev mandrilt Muhu saarele", "8bb4c5", "000000"),
  KV("Parvlaev Muhu saarelt mandrile", "8bb4c5", "000000"),
  RH("Parvlaev mandrilt Hiiumaale", "8bb4c5", "000000"),
  HR("Parvlaev Hiiumaalt mandrile", "8bb4c5", "000000");

  private final String description;
  private final String color;
  private final String textColor;

  DirectionInfo(String description, String color, String textColor) {
    this.description = description;
    this.color = color;
    this.textColor = textColor;
  }

  /** The direction's code in the API, which is this constant's own name. */
  public String code() {
    return name();
  }

  /** What the crossing is, in Estonian, saying more than the route's name already does. */
  public String description() {
    return description;
  }

  /** The line's colour, as six hex digits without {@code #}. */
  public String color() {
    return color;
  }

  /** The colour of text drawn on {@link #color()}, as six hex digits without {@code #}. */
  public String textColor() {
    return textColor;
  }

  /** Where the route is listed among the others, lowest first. */
  public int sortOrder() {
    return ordinal() + 1;
  }

  /**
   * The direction with the given API code, or empty for a code this table has never heard of.
   *
   * <p>A blank or unknown code is not an error here: the route still goes out with everything the
   * API gave, just without the decoration only this table knows.
   */
  public static Optional<DirectionInfo> byCode(String code) {
    if (code == null) {
      return Optional.empty();
    }
    return Arrays.stream(values())
        .filter(direction -> direction.code().equalsIgnoreCase(code))
        .findFirst();
  }
}

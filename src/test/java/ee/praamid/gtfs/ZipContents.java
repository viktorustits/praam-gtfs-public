package ee.praamid.gtfs;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** What a zip archive holds, read for the tests that look into the archives we serve. */
public final class ZipContents {

  private ZipContents() {
  }

  /**
   * Each entry's name and content as UTF-8 text, in the archive's order.
   *
   * @throws AssertionError if {@code zip} is not a zip archive
   */
  public static Map<String, String> read(byte[] zip) {
    Map<String, String> entries = new LinkedHashMap<>();
    try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
      for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
        entries.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
      }
    } catch (IOException e) {
      throw new AssertionError("not a readable zip archive", e);
    }
    return entries;
  }

  /** The GTFS files we publish, every one of which has records whenever there are sailings. */
  public static final List<String> FEED_FILES = List.of("agency.txt", "calendar_dates.txt",
      "feed_info.txt", "routes.txt", "stop_times.txt", "stops.txt", "trips.txt");

  /**
   * The feed files of {@code archive} that are missing, have no record under their header, or
   * whose first record is empty: nothing, for an archive with sailings in it.
   */
  public static List<String> feedFilesWithoutRecords(Map<String, String> archive) {
    return FEED_FILES.stream()
        .filter(file -> {
          List<String> lines = archive.getOrDefault(file, "").lines().toList();
          return lines.size() < 2 || lines.get(1).replace(",", "").isBlank();
        })
        .toList();
  }
}

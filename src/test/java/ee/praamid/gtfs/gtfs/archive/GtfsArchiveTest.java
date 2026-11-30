package ee.praamid.gtfs.gtfs.archive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.ZipContents;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.onebusaway.gtfs.impl.GtfsDaoImpl;
import org.onebusaway.gtfs.model.Agency;

class GtfsArchiveTest {

  @TempDir
  Path dir;

  /** Not the time it was written, which would make every archive differ from the last. */
  @Test
  void stampsEveryEntryWithTheFixedTime() throws IOException {
    Map<String, LocalDateTime> times = new LinkedHashMap<>();
    try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(GtfsArchive.toZipBytes(feed())))) {
      for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
        times.put(entry.getName(), entry.getTimeLocal());
      }
    }

    assertTrue(times.containsKey("agency.txt"), times.toString());
    times.forEach((name, time) -> assertEquals(GtfsArchive.ENTRY_TIME, time, name));
  }

  /** Fixing the times changes nothing else: the writer's files, in its order, with its content. */
  @Test
  void keepsWhatTheWriterWrote() throws IOException {
    Path written = dir.resolve("feed.zip");
    GtfsArchive.write(feed(), written);

    assertEquals(List.copyOf(ZipContents.read(Files.readAllBytes(written)).entrySet()),
        List.copyOf(ZipContents.read(GtfsArchive.toZipBytes(feed())).entrySet()));
  }

  @Test
  void writesIntoADirectoryThatDoesNotExistYet() throws IOException {
    Path written = dir.resolve("deeper/still/feed.zip");

    GtfsArchive.write(feed(), written);

    assertTrue(Files.isRegularFile(written));
  }

  private static GtfsDaoImpl feed() {
    Agency agency = new Agency();
    agency.setId("PRAAMID");
    agency.setName("Praamid");
    agency.setUrl("https://www.praamid.ee");
    agency.setTimezone("Europe/Tallinn");
    GtfsDaoImpl feed = new GtfsDaoImpl();
    feed.saveEntity(agency);
    return feed;
  }
}

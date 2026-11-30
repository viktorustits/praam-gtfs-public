package ee.praamid.gtfs.gtfs.archive;

import ee.praamid.gtfs.logging.ApplicationError;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.commons.io.FileUtils;
import org.onebusaway.gtfs.serialization.GtfsWriter;
import org.onebusaway.gtfs.services.GtfsDao;

/**
 * Writes a feed out as the GTFS archive consumers fetch.
 *
 * <p>The library's {@link GtfsWriter} does the serialising, including which columns each file
 * carries; all this adds is somewhere for the bytes to go, since the writer only writes to a file,
 * and, for the archive served, the same bytes for the same feed.
 */
public final class GtfsArchive {

  /**
   * The time every entry of {@link #toZipBytes} carries: the earliest a zip can hold, as
   * reproducible builds use. The writer would stamp each with the time it was written, which makes
   * two archives of the same feed differ.
   */
  static final LocalDateTime ENTRY_TIME = LocalDateTime.of(1980, 1, 1, 0, 0);

  private GtfsArchive() {
  }

  /** Writes to a {@code .zip} path, or to a directory of {@code .txt} files for any other path. */
  public static void write(GtfsDao feed, Path target) throws IOException {
    FileUtils.createParentDirectories(target.toFile());
    GtfsWriter writer = new GtfsWriter();
    writer.setOutputLocation(target.toFile());
    writer.run(feed);
  }

  /**
   * The archive in memory, for serving over HTTP. The same feed always gives the same bytes: every
   * entry carries {@link #ENTRY_TIME} rather than the time it was written, so identical archives
   * can be recognised by their content alone.
   */
  public static byte[] toZipBytes(GtfsDao feed) {
    Path zip = null;
    try {
      zip = Files.createTempFile("praamid-gtfs-", ".zip");
      write(feed, zip);
      return withFixedEntryTimes(Files.readAllBytes(zip));
    } catch (IOException e) {
      throw ApplicationError.GTFS_ARCHIVE_WRITE_FAILED.withArgs(e);
    } finally {
      if (zip != null) {
        FileUtils.deleteQuietly(zip.toFile()); // a temporary file: the system cleans up what this cannot
      }
    }
  }

  /** {@code zip} again, entries in the same order, each with {@link #ENTRY_TIME} and nothing else. */
  private static byte[] withFixedEntryTimes(byte[] zip) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream(zip.length);
    try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip));
        ZipOutputStream rewritten = new ZipOutputStream(out)) {
      for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
        ZipEntry copy = new ZipEntry(entry.getName());
        copy.setTimeLocal(ENTRY_TIME);
        rewritten.putNextEntry(copy);
        in.transferTo(rewritten);
        rewritten.closeEntry();
      }
    }
    return out.toByteArray();
  }
}

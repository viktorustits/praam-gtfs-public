package ee.praamid.gtfs.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ee.praamid.gtfs.logging.ApplicationException;
import ee.praamid.gtfs.logging.ApplicationError;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The local storage against a real directory; how copies are kept, which {@link AbstractFileStorage}
 * shares with every storage, is tested through it. The clock is fixed and a file's age is set through its
 * last-modified time, which is what retention is judged by.
 */
class LocalFileStorageTest {

  private static final Instant NOW = Instant.parse("2026-11-23T12:00:00.123Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private static final byte[] OLD = bytes("old");
  private static final byte[] NEW = bytes("new");

  @TempDir
  Path dir;

  @Test
  void savesTheContentUnderTheNamePrefixedWithTheTimeSaved() throws IOException {
    Path saved = dir.resolve(storage(1).save("a.zip", NEW).orElseThrow());

    assertEquals(dir.resolve("20261123T120000.123Z_a.zip"), saved);
    assertArrayEquals(NEW, Files.readAllBytes(saved));
  }

  /** A save of new content never overwrites an earlier one, even in the same instant. */
  @Test
  void keepsEveryChangeAsAFileOfItsOwn() throws IOException {
    FileStorage storage = storage(1);

    storage.save("a.zip", OLD);
    storage.save("a.zip", NEW);
    storage.save("a.zip", OLD);

    assertEquals(List.of("20261123T120000.123Z_a-1.zip", "20261123T120000.123Z_a-2.zip",
        "20261123T120000.123Z_a.zip"), files());
    assertArrayEquals(OLD, Files.readAllBytes(dir.resolve("20261123T120000.123Z_a.zip")));
  }

  /** The same content again is not written again: the copy already saved stands for it. */
  @Test
  void savingTheSameContentAgainKeepsTheOneFile() throws IOException {
    FileStorage storage = storage(1);

    String first = storage.save("a.zip", NEW).orElseThrow();
    String second = storage.save("a.zip", bytes("new")).orElseThrow();

    assertEquals(first, second);
    assertEquals(List.of("20261123T120000.123Z_a.zip"), files());
  }

  /** Its last-modified time tells when the content was last saved, while its name tells when first. */
  @Test
  void savingTheSameContentAgainMovesItsLastModifiedTime() throws IOException {
    MutableClock clock = new MutableClock(NOW);
    FileStorage storage = new LocalFileStorage(StubFileStorageConfig.enabledIn(dir), clock);
    Path saved = dir.resolve(storage.save("a.zip", NEW).orElseThrow());

    clock.advance(Duration.ofHours(20));
    storage.save("a.zip", NEW);

    assertEquals(FileTime.from(NOW.plus(Duration.ofHours(20))), Files.getLastModifiedTime(saved));
  }

  /** Content still being saved is still being served: it outlives the retention it was first saved in. */
  @Test
  void cleanUpKeepsContentThatIsStillBeingSaved() throws IOException {
    MutableClock clock = new MutableClock(NOW);
    FileStorage storage = new LocalFileStorage(StubFileStorageConfig.enabledIn(dir), clock);
    storage.save("a.zip", NEW);

    clock.advance(Duration.ofHours(20));
    storage.save("a.zip", NEW);
    clock.advance(Duration.ofHours(20));
    storage.cleanUp();

    assertEquals(List.of("20261123T120000.123Z_a.zip"), files());
  }

  @Test
  void savingDifferentContentWritesANewFile() throws IOException {
    FileStorage storage = storage(1);

    storage.save("a.zip", OLD);
    storage.save("a.zip", NEW);

    assertEquals(List.of("20261123T120000.123Z_a-1.zip", "20261123T120000.123Z_a.zip"), files());
  }

  /** The name is part of what was saved: the same bytes under another name are another file. */
  @Test
  void savingTheSameContentUnderAnotherNameWritesANewFile() throws IOException {
    FileStorage storage = storage(1);

    storage.save("a.zip", NEW);
    storage.save("b.zip", NEW);

    assertEquals(List.of("20261123T120000.123Z_a.zip", "20261123T120000.123Z_b.zip"), files());
  }

  /** Only the last save is compared: content saved before it is saved again. */
  @Test
  void savingContentFromBeforeTheLastSaveWritesANewFile() throws IOException {
    FileStorage storage = storage(1);

    storage.save("a.zip", OLD);
    storage.save("a.zip", NEW);
    storage.save("a.zip", OLD);

    assertEquals(3, files().size());
  }

  /** A copy deleted since, by the cleanup or by hand, no longer stands for the content: it is saved anew. */
  @Test
  void savingTheSameContentAgainAfterItsCopyIsGoneWritesItAgain() throws IOException {
    MutableClock clock = new MutableClock(NOW);
    FileStorage storage = new LocalFileStorage(StubFileStorageConfig.enabledIn(dir), clock);
    Files.delete(dir.resolve(storage.save("a.zip", NEW).orElseThrow()));

    clock.advance(AbstractFileStorage.TOUCH_INTERVAL);
    Path saved = dir.resolve(storage.save("a.zip", NEW).orElseThrow());

    assertArrayEquals(NEW, Files.readAllBytes(saved));
  }

  /** Touching is not worth it more often: within the interval the copy is taken to be there still. */
  @Test
  void savingTheSameContentAgainWithinTheTouchIntervalLeavesTheCopyAlone() throws IOException {
    MutableClock clock = new MutableClock(NOW);
    FileStorage storage = new LocalFileStorage(StubFileStorageConfig.enabledIn(dir), clock);
    Path saved = dir.resolve(storage.save("a.zip", NEW).orElseThrow());
    FileTime written = Files.getLastModifiedTime(saved);

    clock.advance(AbstractFileStorage.TOUCH_INTERVAL.minusMillis(1));
    storage.save("a.zip", NEW);

    assertEquals(written, Files.getLastModifiedTime(saved));
    assertEquals(1, files().size());
  }

  @Test
  void cleanUpDeletesFilesPastTheRetention() throws IOException {
    age(Files.write(dir.resolve("stale.zip"), OLD), Duration.ofDays(3));
    age(Files.write(dir.resolve("kept.zip"), OLD), Duration.ofDays(3).minusMinutes(1));

    storage(3).cleanUp();

    assertEquals(List.of("kept.zip"), files());
  }

  @Test
  void cleanUpOfAMissingDirectoryDoesNothing() {
    new LocalFileStorage(StubFileStorageConfig.enabledIn(dir.resolve("never-created")), CLOCK).cleanUp();

    assertFalse(Files.exists(dir.resolve("never-created")));
  }

  /** Saving runs the cleanup first: expired files go even if the job has not run yet. */
  @Test
  void savingDeletesExpiredFilesFirst() throws IOException {
    age(Files.write(dir.resolve("stale.zip"), OLD), Duration.ofDays(30));

    storage(1).save("a.zip", NEW);

    assertEquals(List.of("20261123T120000.123Z_a.zip"), files());
  }

  /** The directory never goes over the limit: room is made before the file is written. */
  @Test
  void savingMakesRoomByDeletingTheOldestFiles() throws IOException {
    age(Files.write(dir.resolve("oldest.zip"), new byte[4]), Duration.ofHours(3));
    age(Files.write(dir.resolve("older.zip"), new byte[4]), Duration.ofHours(2));
    age(Files.write(dir.resolve("recent.zip"), new byte[4]), Duration.ofHours(1));

    new LocalFileStorage(StubFileStorageConfig.enabledIn(dir).withMaxSize(10), CLOCK).save("a.zip", new byte[4]);

    assertEquals(List.of("20261123T120000.123Z_a.zip", "recent.zip"), files());
    assertTrue(size() <= 10, "holds " + size() + " bytes");
  }

  @Test
  void savingWithRoomToSpareDeletesNothing() throws IOException {
    age(Files.write(dir.resolve("old.zip"), new byte[4]), Duration.ofHours(3));

    new LocalFileStorage(StubFileStorageConfig.enabledIn(dir).withMaxSize(8), CLOCK).save("a.zip", new byte[4]);

    assertEquals(List.of("20261123T120000.123Z_a.zip", "old.zip"), files());
  }

  /** What is being saved is the trace of the response being served: it is saved, whatever its size. */
  @Test
  void savingAFileOverTheMaxSizeAloneKeepsOnlyThatFile() throws IOException {
    age(Files.write(dir.resolve("old.zip"), new byte[4]), Duration.ofHours(3));

    new LocalFileStorage(StubFileStorageConfig.enabledIn(dir).withMaxSize(10), CLOCK).save("big.zip", new byte[20]);

    assertEquals(List.of("20261123T120000.123Z_big.zip"), files());
  }

  /** Kept for more than a day, each UTC day's files go in a directory of their own. */
  @Test
  void savesIntoADirectoryPerDayWhenKeptForMoreThanADay() throws IOException {
    String key = storage(3).save("a.zip", NEW).orElseThrow();

    assertEquals("2026-11-23/20261123T120000.123Z_a.zip", key);
    Path saved = dir.resolve(key);
    assertArrayEquals(NEW, Files.readAllBytes(saved));
  }

  @Test
  void savesStraightIntoTheDirectoryWhenKeptForADay() {
    String key = storage(1).save("a.zip", NEW).orElseThrow();

    assertEquals(dir, dir.resolve(key).getParent());
  }

  /** A day directory goes once its last file has. */
  @Test
  void cleanUpDeletesExpiredFilesInDayDirectoriesAndTheDirectoriesLeftEmpty() throws IOException {
    age(Files.write(Files.createDirectory(dir.resolve("2026-11-19")).resolve("stale.zip"), OLD),
        Duration.ofDays(4));
    age(Files.write(Files.createDirectory(dir.resolve("2026-11-22")).resolve("kept.zip"), OLD),
        Duration.ofDays(1));

    storage(3).cleanUp();

    assertEquals(List.of("2026-11-22", "2026-11-22/kept.zip"), files());
  }

  @Test
  void countsFilesInDayDirectoriesAgainstTheMaxSize() throws IOException {
    age(Files.write(Files.createDirectory(dir.resolve("2026-11-22")).resolve("old.zip"), new byte[4]),
        Duration.ofDays(1));

    new LocalFileStorage(StubFileStorageConfig.enabledIn(dir).withDays(3).withMaxSize(4), CLOCK)
        .save("a.zip", new byte[4]);

    assertEquals(List.of("2026-11-23", "2026-11-23/20261123T120000.123Z_a.zip"), files());
  }

  @Test
  void createsTheDirectoryWhenMissing() {
    Path nested = dir.resolve("deeper/still");

    Path saved = nested.resolve(
        new LocalFileStorage(StubFileStorageConfig.enabledIn(nested), CLOCK).save("a.zip", NEW).orElseThrow());

    assertTrue(Files.isRegularFile(saved));
    assertEquals(nested, saved.getParent());
  }

  /** Tracing must never be the reason a request fails. */
  @Test
  void reportsWhatItCannotSaveInsteadOfThrowing() throws IOException {
    Path notADirectory = Files.writeString(dir.resolve("file"), "in the way");

    assertEquals(Optional.empty(), new LocalFileStorage(StubFileStorageConfig.enabledIn(notADirectory), CLOCK).save("a.zip", NEW));
  }

  @Test
  void refusesNamesThatCouldLeaveTheDirectory() {
    FileStorage storage = storage(1);

    for (String name : List.of("../a.zip", "a/b.zip", ".hidden", "")) {
      ApplicationException failure =
          assertThrows(ApplicationException.class, () -> storage.save(name, NEW), name);
      assertEquals(ApplicationError.FILE_STORAGE_FILE_NAME_INVALID, failure.getError(), name);
    }
    assertFalse(Files.exists(dir.resolveSibling("a.zip")));
  }

  /** Over the limit, the oldest go first, and only as many as it takes to get back under. */
  @Test
  void cleanUpOverTheMaxSizeDeletesTheOldestFiles() throws IOException {
    age(Files.write(dir.resolve("oldest.zip"), new byte[4]), Duration.ofHours(4));
    age(Files.write(dir.resolve("older.zip"), new byte[4]), Duration.ofHours(3));
    age(Files.write(dir.resolve("recent.zip"), new byte[4]), Duration.ofHours(2));
    age(Files.write(dir.resolve("newest.zip"), new byte[4]), Duration.ofHours(1));

    new LocalFileStorage(StubFileStorageConfig.enabledIn(dir).withMaxSize(10), CLOCK).cleanUp();

    assertEquals(List.of("newest.zip", "recent.zip"), files());
  }

  @Test
  void cleanUpUnderTheMaxSizeDeletesNothing() throws IOException {
    age(Files.write(dir.resolve("older.zip"), new byte[4]), Duration.ofHours(2));
    age(Files.write(dir.resolve("newer.zip"), new byte[4]), Duration.ofHours(1));

    new LocalFileStorage(StubFileStorageConfig.enabledIn(dir).withMaxSize(8), CLOCK).cleanUp();

    assertEquals(List.of("newer.zip", "older.zip"), files());
  }

  /** The newest file is the trace of the latest response: it stays, whatever its size. */
  @Test
  void cleanUpKeepsTheNewestFileWhateverItsSize() throws IOException {
    age(Files.write(dir.resolve("old.zip"), new byte[4]), Duration.ofHours(2));
    age(Files.write(dir.resolve("big.zip"), new byte[20]), Duration.ofHours(1));

    new LocalFileStorage(StubFileStorageConfig.enabledIn(dir).withMaxSize(10), CLOCK).cleanUp();

    assertEquals(List.of("big.zip"), files());
  }

  /** Expired files are gone before the size is judged, so they cost no newer file its place. */
  @Test
  void cleanUpCountsOnlyUnexpiredFilesAgainstTheMaxSize() throws IOException {
    age(Files.write(dir.resolve("stale.zip"), new byte[8]), Duration.ofDays(2));
    age(Files.write(dir.resolve("older.zip"), new byte[4]), Duration.ofHours(2));
    age(Files.write(dir.resolve("newer.zip"), new byte[4]), Duration.ofHours(1));

    new LocalFileStorage(StubFileStorageConfig.enabledIn(dir).withMaxSize(8), CLOCK).cleanUp();

    assertEquals(List.of("newer.zip", "older.zip"), files());
  }

  /** Only day directories are the storage's own: any other is left as it is, contents and all. */
  @Test
  void cleanUpLeavesOtherDirectoriesAlone() throws IOException {
    Path other = Files.createDirectory(dir.resolve("other"));
    age(Files.write(other.resolve("stale.zip"), OLD), Duration.ofDays(30));
    age(Files.createDirectory(dir.resolve("empty")), Duration.ofDays(30));

    storage(1).cleanUp();

    assertEquals(List.of("empty", "other", "other/stale.zip"), files());
  }

  /** Only files directly in a day directory are its own: one nested deeper, even in a day's name, is not. */
  @Test
  void cleanUpLeavesDirectoriesNestedInDayDirectoriesAlone() throws IOException {
    Path nested = Files.createDirectories(dir.resolve("2026-11-22/2026-11-21"));
    age(Files.write(nested.resolve("stale.zip"), OLD), Duration.ofDays(30));

    storage(3).cleanUp();

    assertEquals(List.of("2026-11-22", "2026-11-22/2026-11-21", "2026-11-22/2026-11-21/stale.zip"), files());
  }

  private LocalFileStorage storage(int days) {
    return new LocalFileStorage(StubFileStorageConfig.enabledIn(dir).withDays(days), CLOCK);
  }

  private static void age(Path file, Duration age) throws IOException {
    Files.setLastModifiedTime(file, FileTime.from(NOW.minus(age)));
  }

  /** Everything under the directory, files and directories, as sorted relative paths. */
  private List<String> files() throws IOException {
    try (var files = Files.walk(dir)) {
      return files.filter(f -> !f.equals(dir))
          .map(f -> dir.relativize(f).toString().replace('\\', '/')).sorted().toList();
    }
  }

  private long size() throws IOException {
    try (var files = Files.walk(dir)) {
      long total = 0;
      for (Path file : files.filter(Files::isRegularFile).toList()) {
        total += Files.size(file);
      }
      return total;
    }
  }

  private static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }
}

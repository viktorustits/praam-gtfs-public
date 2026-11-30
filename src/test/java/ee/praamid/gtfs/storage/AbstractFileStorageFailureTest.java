package ee.praamid.gtfs.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * A storage whose touch or delete fails with an {@link IOException}: a failure of one copy, not of
 * the save or the cleanup.
 */
class AbstractFileStorageFailureTest {

  private static final Instant NOW = Instant.parse("2026-11-23T12:00:00.123Z");

  private final MutableClock clock = new MutableClock(NOW);
  private final MemoryStorage storage = new MemoryStorage(clock);

  /** A copy that cannot be touched is saved again, rather than the save failing. */
  @Test
  void savesAgainWhenTheCopyCannotBeTouched() {
    String first = storage.save("a.zip", bytes("a")).orElseThrow();
    clock.advance(AbstractFileStorage.TOUCH_INTERVAL.plusSeconds(1));
    storage.failTouch = true;

    String second = storage.save("a.zip", bytes("a")).orElseThrow();

    assertNotEquals(first, second);
    assertEquals(Set.of(first, second), storage.files.keySet());
  }

  /** A copy that cannot be deleted is skipped: the cleanup goes on with the rest. */
  @Test
  void cleanUpSkipsACopyThatCannotBeDeleted() {
    String undeletable = storage.save("a.zip", bytes("a")).orElseThrow();
    clock.advance(Duration.ofSeconds(1));
    storage.save("b.zip", bytes("b")).orElseThrow();
    clock.advance(Duration.ofDays(2));
    storage.failDeleteOf = undeletable;

    storage.cleanUp();

    assertEquals(Set.of(undeletable), storage.files.keySet());
  }

  private static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  /** Keeps its copies in memory, touching and deleting them until told to fail. */
  private static final class MemoryStorage extends AbstractFileStorage {

    final Map<String, StoredFile> files = new TreeMap<>();
    private final MutableClock clock;
    boolean failTouch;
    String failDeleteOf;

    MemoryStorage(MutableClock clock) {
      super(StubFileStorageConfig.enabledIn(null), clock);
      this.clock = clock;
    }

    @Override
    protected List<StoredFile> list() {
      return new ArrayList<>(files.values());
    }

    @Override
    protected boolean create(String key, byte[] content) {
      if (files.containsKey(key)) {
        return false;
      }
      files.put(key, new StoredFile(key, content.length, clock.instant()));
      return true;
    }

    @Override
    protected boolean touch(String key, Instant now) throws IOException {
      if (failTouch) {
        throw new IOException("Cannot touch " + key);
      }
      StoredFile file = files.get(key);
      if (file == null) {
        return false;
      }
      files.put(key, new StoredFile(key, file.size(), now));
      return true;
    }

    @Override
    protected void delete(String key) throws IOException {
      if (key.equals(failDeleteOf)) {
        throw new IOException("Cannot delete " + key);
      }
      files.remove(key);
    }

    @Override
    protected String location() {
      return "memory";
    }
  }
}

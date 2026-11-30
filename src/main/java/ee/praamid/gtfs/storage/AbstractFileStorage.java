package ee.praamid.gtfs.storage;

import ee.praamid.gtfs.logging.ApplicationError;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jboss.logging.Logger;

/**
 * How copies are kept, whatever holds them; a subclass only lists, creates, touches and deletes
 * them by key.
 *
 * <p>Every file saved gets a key of its own, prefixed with the UTC time it was saved
 * ({@code 20261123T120000.123Z_gtfs.zip}), so no save overwrites another. Kept for one day, keys
 * sit at the root; kept for more, under a prefix per UTC day
 * ({@code 2026-11-23/20261123T120000.123Z_gtfs.zip}).
 *
 * <p>Content already saved is not saved again: when a file is saved under the same name and with
 * the same content (by SHA-256) as the last one, the copy already kept is touched instead, its
 * last-modified time moved to now, at most once every {@link #TOUCH_INTERVAL}. So a key tells when
 * its content was first saved, its last-modified time (to within that interval) when it was last,
 * and the copy still being saved never expires. Only the last save is remembered, and only in
 * memory: after a restart, the first save writes a new copy.
 *
 * <p>Copies older than {@code file-storage.days}, judged by their last-modified time, are deleted.
 * All are kept under {@code file-storage.max-size} by deleting the oldest. Both happen before every
 * new copy is written, which makes room for it, and in {@link #cleanUp()}, which the scheduler runs
 * every {@code file-storage.cleanup-interval} (see {@link FileStorageCleanup}). A file that alone is
 * over the limit is still saved, with everything older deleted; the newest is never deleted to make
 * room.
 *
 * <p>Only keys at the root and directly under a day prefix are the storage's own: anything else
 * where it keeps them is left alone.
 *
 * <p>Saving never fails the caller: a file that cannot be saved is logged and skipped.
 */
public abstract class AbstractFileStorage implements FileStorage {

  private static final Logger LOG = Logger.getLogger(AbstractFileStorage.class);

  /** How often a copy saved again is touched at most; between touches it is left as it is. */
  static final Duration TOUCH_INTERVAL = Duration.ofMinutes(1);

  /** Names become part of keys, so nothing that could leave the storage's root is allowed. */
  private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");

  /** A day prefix's name; only prefixes named so are looked into, or deleted, by the cleanup. */
  protected static final Pattern DAY_NAME = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

  /** A key the storage owns: at the root, or directly under a day prefix. */
  private static final Pattern OWN_KEY = Pattern.compile("(" + DAY_NAME.pattern() + "/)?[^/]+");

  private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

  /** Sorts by time when listed by name, and holds no character a file system could object to. */
  private static final DateTimeFormatter TIMESTAMP =
      DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss.SSS'Z'").withZone(ZoneOffset.UTC);

  private final int days;
  private final long maxSize;
  private final Clock clock;
  /** The last copy written, to recognise a save of the same content; null until one is. */
  private Saved last;

  /** {@code config} is valid: {@link FileStorageBeans} has checked it. */
  protected AbstractFileStorage(FileStorageConfig config, Clock clock) {
    this.days = config.days();
    this.maxSize = config.maxSize().asLongValue();
    this.clock = clock;
  }

  /**
   * {@inheritDoc}
   *
   * <p>The key is the time it is saved and {@code name}, with {@code -1}, {@code -2}... before its
   * extension if that key is taken (two saves in the same millisecond). First deletes the expired
   * copies, then the oldest of the rest until there is room for it under
   * {@code file-storage.max-size}. If the last copy written had the same name and content and is
   * still there, nothing is written: that copy's key is returned.
   */
  @Override
  public Optional<String> save(String name, byte[] content) {
    validateName(name);
    byte[] hash = sha256(content);
    try {
      synchronized (this) {
        Instant now = clock.instant();
        if (last != null && last.isOf(name, hash) && isStillThere(last, now)) {
          return Optional.of(last.key());
        }
        Optional<String> saved = write(name, content, now);
        last = saved.map(key -> new Saved(name, hash, key, now)).orElse(null);
        return saved;
      }
    } catch (RuntimeException e) {
      LOG.warnf(e, ApplicationError.FILE_STORAGE_SAVE_FAILED.getMessage(), name, location());
      return Optional.empty();
    }
  }

  /**
   * Deletes the expired copies and the oldest of the rest while over {@code file-storage.max-size},
   * keeping the newest whatever its size. One that cannot be read or deleted is logged and skipped.
   */
  @Override
  public synchronized void cleanUp() {
    try {
      prune(clock.instant(), 0);
    } catch (RuntimeException e) {
      LOG.warnf(e, ApplicationError.FILE_STORAGE_CLEANUP_FAILED.getMessage(), location());
    }
  }

  /** A copy written, with what it was saved as, and when it was last touched. */
  private record Saved(String name, byte[] hash, String key, Instant touched) {

    boolean isOf(String otherName, byte[] otherHash) {
      return name.equals(otherName) && MessageDigest.isEqual(hash, otherHash);
    }
  }

  /**
   * Whether {@code saved} still stands for its content: touched within the interval, or touched
   * now. One that is gone, or cannot be touched, is to be saved again.
   */
  private boolean isStillThere(Saved saved, Instant now) {
    if (saved.touched().plus(TOUCH_INTERVAL).isAfter(now)) {
      return true;
    }
    try {
      if (touch(saved.key(), now)) {
        last = new Saved(saved.name(), saved.hash(), saved.key(), now);
        return true;
      }
      return false; // deleted by the cleanup, or by hand: save it again
    } catch (IOException e) {
      LOG.warnf(e, ApplicationError.FILE_STORAGE_TOUCH_FAILED.getMessage(), saved.key(), location());
      return false;
    }
  }

  /** Writes {@code content} under a new key, after making room for it. */
  private Optional<String> write(String name, byte[] content, Instant now) {
    prune(now, content.length);
    String prefix = days > 1 ? DAY.format(now) + "/" : "";
    String fullName = TIMESTAMP.format(now) + "_" + name;
    int dot = fullName.lastIndexOf('.');
    String base = dot > 0 ? fullName.substring(0, dot) : fullName;
    String extension = dot > 0 ? fullName.substring(dot) : "";
    try {
      for (int i = 0; ; i++) {
        String key = prefix + (i == 0 ? fullName : base + "-" + i + extension);
        if (create(key, content)) {
          return Optional.of(key);
        }
        // saved in the same millisecond as another: try the next suffix
      }
    } catch (IOException e) {
      LOG.warnf(e, ApplicationError.FILE_STORAGE_SAVE_FAILED.getMessage(), name, location());
      return Optional.empty();
    }
  }

  /**
   * Deletes the copies past the retention, then the oldest of the rest until {@code incoming} more
   * bytes fit under {@code file-storage.max-size}. With nothing incoming, the newest copy is kept
   * whatever its size; with a file incoming, that will be the newest, and all the rest may go.
   */
  private void prune(Instant now, long incoming) {
    Instant cutoff = now.minus(Duration.ofDays(days));
    List<StoredFile> kept = new ArrayList<>();
    long total = 0;
    for (StoredFile file : list()) {
      if (file.modified().isAfter(cutoff)) {
        kept.add(file);
        total += file.size();
      } else {
        delete(file);
      }
    }
    long limit = maxSize - incoming;
    if (total > limit) {
      kept.sort(Comparator.comparing(StoredFile::modified).thenComparing(StoredFile::key));
      List<StoredFile> deletable = incoming > 0 ? kept : kept.subList(0, kept.size() - 1);
      for (StoredFile file : deletable) {
        if (total <= limit) {
          break;
        }
        if (delete(file)) {
          total -= file.size();
        }
      }
      if (total > limit) {
        LOG.warnf(ApplicationError.FILE_STORAGE_OVER_LIMIT.getMessage(), location(), maxSize, total, incoming);
      }
    }
    afterPrune();
  }

  /** Whether {@code file} is gone afterwards. */
  private boolean delete(StoredFile file) {
    try {
      delete(file.key());
      return true;
    } catch (IOException e) {
      LOG.warnf(e, ApplicationError.FILE_STORAGE_DELETE_FAILED.getMessage(), file.key(), location());
      return false;
    }
  }

  /** A copy kept: its key, its size in bytes, and when it was last modified. */
  protected record StoredFile(String key, long size, Instant modified) {
  }

  /**
   * The storage's own copies: those whose keys pass {@link #isOwnKey}, as far as they can be listed, logging what cannot. None if there is nowhere
   * they are kept yet.
   */
  protected abstract List<StoredFile> list();

  /**
   * Writes {@code content} under {@code key}, making the day prefix, or the root, if need be.
   *
   * @return false, writing nothing, if {@code key} is taken
   */
  protected abstract boolean create(String key, byte[] content) throws IOException;

  /**
   * Moves the last-modified time of {@code key} to {@code now}, or as near to it as the storage can.
   *
   * @return false if there is no {@code key} to touch
   */
  protected abstract boolean touch(String key, Instant now) throws IOException;

  /** Deletes {@code key}; one already gone is no failure. */
  protected abstract void delete(String key) throws IOException;

  /** Runs after each pruning; a storage whose day prefixes outlive their copies deletes them here. */
  protected void afterPrune() {
  }

  /** Where the copies are kept, for log messages. */
  protected abstract String location();

  /** Whether {@code key} is one of the storage's own: at the root, or directly under a day prefix. */
  protected static boolean isOwnKey(String key) {
    return OWN_KEY.matcher(key).matches();
  }

  static void validateName(String name) {
    if (name == null || !NAME.matcher(name).matches()) {
      throw ApplicationError.FILE_STORAGE_FILE_NAME_INVALID.withArgs(name);
    }
  }

  private static byte[] sha256(byte[] content) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(content);
    } catch (NoSuchAlgorithmException e) {
      throw ApplicationError.FILE_STORAGE_SHA256_UNAVAILABLE.withArgs(e);
    }
  }
}

package ee.praamid.gtfs.storage;

import ee.praamid.gtfs.logging.ApplicationError;
import java.io.File;
import java.io.FileFilter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.io.filefilter.DirectoryFileFilter;
import org.apache.commons.io.filefilter.FileFileFilter;
import org.apache.commons.io.filefilter.IOFileFilter;
import org.apache.commons.io.filefilter.RegexFileFilter;
import org.jboss.logging.Logger;

/**
 * Keeps the copies as files in {@code file-storage.local.directory}, created when missing; a day
 * prefix is a subdirectory, deleted once the cleanup has left it empty. How they are kept is
 * {@link AbstractFileStorage}'s; the file handling is Commons IO's.
 *
 * <p>Files are written straight under their final name, so one is visible while it is being
 * written, and a crash can leave it cut short; the cleanup deletes it once it is old enough, like
 * any other. That a key is free is checked before it is written, which is safe as long as one
 * application owns the directory, since {@link AbstractFileStorage} saves one file at a time.
 */
public class LocalFileStorage extends AbstractFileStorage {

  private static final Logger LOG = Logger.getLogger(LocalFileStorage.class);

  private static final IOFileFilter DAY_DIRECTORIES =
      DirectoryFileFilter.DIRECTORY.and(new RegexFileFilter(DAY_NAME));

  private final Path directory;

  /** {@code config} is valid and names a directory: {@link FileStorageBeans} has checked it. */
  public LocalFileStorage(FileStorageConfig config, Clock clock) {
    super(config, clock);
    this.directory = config.local().directory().orElseThrow();
  }

  /**
   * {@inheritDoc}
   *
   * <p>A file deleted while it is being listed counts as expired, and its deletion as done. If the
   * directory cannot be listed at all, nothing is.
   */
  @Override
  protected List<StoredFile> list() {
    List<StoredFile> files = new ArrayList<>();
    if (!Files.isDirectory(directory)) {
      return files;
    }
    try {
      for (File file : FileUtils.listFiles(directory.toFile(), FileFileFilter.INSTANCE, DAY_DIRECTORIES)) {
        String key = FilenameUtils.separatorsToUnix(directory.relativize(file.toPath()).toString());
        if (isOwnKey(key)) {
          files.add(new StoredFile(key, file.length(), Instant.ofEpochMilli(file.lastModified())));
        }
      }
    } catch (UncheckedIOException e) {
      LOG.warnf(e, ApplicationError.FILE_STORAGE_LIST_FAILED.getMessage(), directory);
      return List.of();
    }
    return files;
  }

  @Override
  protected boolean create(String key, byte[] content) throws IOException {
    File file = directory.resolve(key).toFile();
    if (file.exists()) {
      return false;
    }
    FileUtils.writeByteArrayToFile(file, content);
    return true;
  }

  /** The JDK's: Commons IO's {@code touch} would make a file that is gone, and only touch to now. */
  @Override
  protected boolean touch(String key, Instant now) throws IOException {
    try {
      Files.setLastModifiedTime(directory.resolve(key), FileTime.from(now));
      return true;
    } catch (NoSuchFileException e) {
      return false;
    }
  }

  @Override
  protected void delete(String key) throws IOException {
    Files.deleteIfExists(directory.resolve(key));
  }

  /** Deletes the day directories that hold nothing. */
  @Override
  protected void afterPrune() {
    File[] days = directory.toFile().listFiles((FileFilter) DAY_DIRECTORIES);
    if (days == null) {
      return; // no directory yet, or it cannot be listed: nothing to do either way
    }
    for (File day : days) {
      try {
        if (FileUtils.isEmptyDirectory(day)) {
          Files.deleteIfExists(day.toPath());
        }
      } catch (DirectoryNotEmptyException e) {
        // written to since it was looked at
      } catch (IOException e) {
        LOG.warnf(e, ApplicationError.FILE_STORAGE_DIRECTORY_DELETE_FAILED.getMessage(), day);
      }
    }
  }

  @Override
  protected String location() {
    return directory.toString();
  }
}

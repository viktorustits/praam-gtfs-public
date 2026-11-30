package ee.praamid.gtfs.storage;

import ee.praamid.gtfs.logging.ApplicationError;
import io.minio.BucketExistsArgs;
import io.minio.CopyObjectArgs;
import io.minio.Directive;
import io.minio.ListObjectsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.Result;
import io.minio.SourceObject;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import io.minio.errors.MinioException;
import io.minio.messages.Item;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jboss.logging.Logger;

/**
 * Keeps the copies as objects in the {@code file-storage.minio.bucket} bucket of the MinIO (or any
 * S3-compatible) server at {@code file-storage.minio.url}, creating the bucket when missing; a day
 * prefix is part of the object's key. How they are kept is {@link AbstractFileStorage}'s.
 *
 * <p>An object cannot be touched in place: it is copied onto itself, on the server, with a
 * {@code last-saved} metadata entry, which gives it a new last-modified time. That time is the
 * server's, not {@code now}, so the retention is judged by the server's clock.
 *
 * <p>A server that cannot be reached fails only the save or cleanup at hand, which is logged; the
 * next one tries again.
 */
public class MinioFileStorage extends AbstractFileStorage {

  private static final Logger LOG = Logger.getLogger(MinioFileStorage.class);

  /** What the server answers when there is no such object, or no such bucket. */
  private static final Set<String> NOT_FOUND = Set.of("NoSuchKey", "NoSuchObject", "NotFound");
  private static final String NO_SUCH_BUCKET = "NoSuchBucket";

  private final MinioClient client;
  private final String bucket;
  private final String url;
  /** Known to exist: checked, or created, before the first write. */
  private boolean bucketExists;

  /**
   * {@code config} is valid and names a server, bucket and credentials: {@link FileStorageBeans}
   * has checked it. Nothing is sent to the server until the first save or cleanup.
   *
   * @throws IllegalArgumentException if {@code file-storage.minio.url} is not a usable URL
   */
  public MinioFileStorage(FileStorageConfig config, Clock clock) {
    super(config, clock);
    FileStorageConfig.Minio minio = config.minio();
    this.url = minio.url().orElseThrow();
    this.bucket = minio.bucket().orElseThrow();
    this.client = MinioClient.builder()
        .endpoint(url)
        .credentials(minio.accessKey().orElseThrow(), minio.secretKey().orElseThrow())
        .build();
  }

  @Override
  protected List<StoredFile> list() {
    List<StoredFile> files = new ArrayList<>();
    Iterable<Result<Item>> items =
        client.listObjects(ListObjectsArgs.builder().bucket(bucket).recursive(true).build());
    for (Result<Item> result : items) {
      try {
        Item item = result.get();
        if (!item.isDir() && isOwnKey(item.objectName())) {
          files.add(new StoredFile(item.objectName(), item.size(), item.lastModified().toInstant()));
        }
      } catch (ErrorResponseException e) {
        if (NO_SUCH_BUCKET.equals(code(e))) {
          return files; // nothing saved yet
        }
        LOG.warnf(e, ApplicationError.FILE_STORAGE_LIST_FAILED.getMessage(), location());
        return files;
      } catch (MinioException e) {
        LOG.warnf(e, ApplicationError.FILE_STORAGE_LIST_FAILED.getMessage(), location());
        return files;
      }
    }
    return files;
  }

  @Override
  protected boolean create(String key, byte[] content) throws IOException {
    try {
      ensureBucket();
      if (exists(key)) {
        return false;
      }
      client.putObject(PutObjectArgs.builder().bucket(bucket).object(key)
          .data(content, content.length).build());
      return true;
    } catch (MinioException e) {
      if (e instanceof ErrorResponseException error && NO_SUCH_BUCKET.equals(code(error))) {
        bucketExists = false; // deleted since: made again on the next save
      }
      throw new IOException(
          ApplicationError.FILE_STORAGE_WRITE_FAILED.getMessage().formatted(key, location()), e);
    }
  }

  @Override
  protected boolean touch(String key, Instant now) throws IOException {
    try {
      client.copyObject(CopyObjectArgs.builder().bucket(bucket).object(key)
          .source(SourceObject.builder().bucket(bucket).object(key).build())
          .metadataDirective(Directive.REPLACE)
          .userMetadata(Map.of("last-saved", now.toString()))
          .build());
      return true;
    } catch (ErrorResponseException e) {
      if (NOT_FOUND.contains(code(e)) || NO_SUCH_BUCKET.equals(code(e))) {
        return false;
      }
      throw new IOException(
          ApplicationError.FILE_STORAGE_OBJECT_TOUCH_FAILED.getMessage().formatted(key, location()), e);
    } catch (MinioException e) {
      throw new IOException(
          ApplicationError.FILE_STORAGE_OBJECT_TOUCH_FAILED.getMessage().formatted(key, location()), e);
    }
  }

  @Override
  protected void delete(String key) throws IOException {
    try {
      client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());
    } catch (MinioException e) {
      throw new IOException(
          ApplicationError.FILE_STORAGE_DELETE_FAILED.getMessage().formatted(key, location()), e);
    }
  }

  @Override
  protected String location() {
    return "bucket " + bucket + " at " + url;
  }

  private void ensureBucket() throws MinioException {
    if (bucketExists) {
      return;
    }
    if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
      try {
        client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
      } catch (ErrorResponseException e) {
        if (!"BucketAlreadyOwnedByYou".equals(code(e))) {
          throw e; // made by another instance in the meantime is fine; anything else is not
        }
      }
    }
    bucketExists = true;
  }

  private boolean exists(String key) throws MinioException {
    try {
      client.statObject(StatObjectArgs.builder().bucket(bucket).object(key).build());
      return true;
    } catch (ErrorResponseException e) {
      if (NOT_FOUND.contains(code(e))) {
        return false;
      }
      throw e;
    }
  }

  private static String code(ErrorResponseException e) {
    return e.errorResponse() == null ? null : e.errorResponse().code();
  }
}

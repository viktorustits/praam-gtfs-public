package ee.praamid.gtfs.businesslogic.v1;

import ee.praamid.gtfs.gtfs.archive.GtfsArchive;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.mobilitydata.gtfsvalidator.input.CountryCode;
import org.mobilitydata.gtfsvalidator.input.DateForValidation;
import org.mobilitydata.gtfsvalidator.input.GtfsInput;
import org.mobilitydata.gtfsvalidator.notice.NoticeContainer;
import org.mobilitydata.gtfsvalidator.notice.ResolvedNotice;
import org.mobilitydata.gtfsvalidator.notice.ValidationNotice;
import org.mobilitydata.gtfsvalidator.runner.ValidationRunner;
import org.mobilitydata.gtfsvalidator.table.GtfsFeedLoader;
import org.mobilitydata.gtfsvalidator.util.ServiceIntervalCache;
import org.mobilitydata.gtfsvalidator.validator.ClassGraphDiscovery;
import org.mobilitydata.gtfsvalidator.validator.ValidationContext;
import org.mobilitydata.gtfsvalidator.validator.ValidatorLoader;
import org.mobilitydata.gtfsvalidator.validator.ValidatorLoaderException;
import org.onebusaway.gtfs.services.GtfsDao;

/**
 * Runs the canonical MobilityData validators over a feed we just built.
 *
 * <p>The feed is written out and read back, because the validators work on a loaded feed rather
 * than on entities in hand. That round trip is the point: it judges what we actually serialise, not
 * what we intended to.
 *
 * <p>Test scope only. The validators are a large dependency and discover themselves by scanning the
 * classpath, which is no way to run a service; what we ship is the writer, and this is how we know
 * the writer's output is publishable.
 */
final class FeedValidation {

  private FeedValidation() {
  }

  /** Every notice the validators raise for the feed, errors first. */
  static List<ResolvedNotice<ValidationNotice>> validate(GtfsDao feed, CountryCode countryCode,
      LocalDate date) {
    Path directory = createTemporaryDirectory();
    try {
      GtfsArchive.write(feed, directory);
      return validateDirectory(directory, countryCode, date);
    } catch (IOException e) {
      throw new UncheckedIOException("Could not stage the feed for validation", e);
    } finally {
      deleteRecursively(directory);
    }
  }

  private static List<ResolvedNotice<ValidationNotice>> validateDirectory(Path directory,
      CountryCode countryCode, LocalDate date) throws IOException {
    NoticeContainer notices = new NoticeContainer();
    try (GtfsInput input = GtfsInput.createFromPath(directory, notices)) {
      ValidationRunner.loadAndValidate(
          validatorLoader(),
          new GtfsFeedLoader(ClassGraphDiscovery.discoverTables()),
          notices,
          input,
          ValidationContext.builder()
              .setCountryCode(countryCode)
              .setDateForValidation(new DateForValidation(date))
              // Several validators take this cache as a constructor dependency and the context is
              // the only place they can get it from.
              .set(ServiceIntervalCache.class, new ServiceIntervalCache())
              .build());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Validation was interrupted", e);
    }
    return notices.getResolvedValidationNotices().stream()
        .sorted(Comparator.comparing((ResolvedNotice<ValidationNotice> notice) -> !notice.isError()))
        .toList();
  }

  private static ValidatorLoader validatorLoader() {
    try {
      return ValidatorLoader.createForClasses(
          ClassGraphDiscovery.discoverValidatorsInDefaultPackage());
    } catch (ValidatorLoaderException e) {
      throw new IllegalStateException("Could not load the MobilityData validators", e);
    }
  }

  private static Path createTemporaryDirectory() {
    try {
      return Files.createTempDirectory("gtfs-validate-");
    } catch (IOException e) {
      throw new UncheckedIOException("Could not create a temporary directory", e);
    }
  }

  private static void deleteRecursively(Path directory) {
    try (Stream<Path> paths = Files.walk(directory)) {
      paths.sorted(Comparator.reverseOrder()).forEach(path -> {
        try {
          Files.deleteIfExists(path);
        } catch (IOException e) {
          throw new UncheckedIOException(e);
        }
      });
    } catch (IOException e) {
      throw new UncheckedIOException("Could not clean up " + directory, e);
    }
  }
}

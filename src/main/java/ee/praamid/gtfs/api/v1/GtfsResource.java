package ee.praamid.gtfs.api.v1;

import ee.praamid.gtfs.businesslogic.v1.GtfsFeedService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/**
 * Serves the GTFS Schedule feed as the zip archive the specification asks consumers to fetch.
 *
 * <p>The archive is served from memory for {@code feed.cache-duration} after it was built (off when
 * zero), and rebuilt after that. A copy of each distinct one built is kept (in a directory or a
 * MinIO bucket, see {@code file-storage.type}) for {@code file-storage.days}, for tracing only. The
 * API answers it is built from are cached too, for {@code praamid-client.cache-duration} (see
 * {@code application.properties}), so the feed can lag the API by up to the two durations
 * together.
 */
@Path("/v1/gtfs")
@Tag(name = "GTFS", description = "The ferry timetables as a GTFS Schedule feed")
public class GtfsResource {

  static final String ZIP = "application/zip";

  private static final String FILENAME = "gtfs.zip";

  @Inject
  GtfsFeedService feedService;

  /**
   * The current feed, whose window the service decides.
   *
   * <p>Named {@code gtfs.zip} in the Content-Disposition header so that a browser, and anything
   * else that honours it, saves the download under the name consumers expect, whichever dates it
   * covers.
   *
   * @return the feed as a {@code gtfs.zip} attachment
   */
  @GET
  @Produces(ZIP)
  @Operation(summary = "Get the GTFS feed",
      description = "The GTFS Schedule archive of the confirmed departures from today to"
          + " feed.days days ahead. Served as built for feed.cache-duration, then rebuilt, from"
          + " timetable data that may be up to praamid-client.cache-duration old.")
  @APIResponse(responseCode = "200", description = "The feed, as a gtfs.zip attachment",
      headers = @Header(name = "Content-Disposition", description = "attachment; filename=\"gtfs.zip\"",
          schema = @Schema(type = SchemaType.STRING)),
      content = @Content(mediaType = ZIP,
          schema = @Schema(type = SchemaType.STRING, format = "binary")))
  @APIResponse(responseCode = "500",
      description = "The timetable source is unavailable ([GTFS-003]) or sent data that cannot be"
          + " published ([GTFS-004]), or the feed could not be built ([GTFS-xxx] Internal error)."
          + " The body starts with the error code.",
      content = @Content(mediaType = MediaType.TEXT_PLAIN,
          schema = @Schema(type = SchemaType.STRING)))
  public Response getFeed() {
    return Response.ok(feedService.currentArchive())
        .header("Content-Disposition", "attachment; filename=\"" + FILENAME + "\"")
        .build();
  }
}

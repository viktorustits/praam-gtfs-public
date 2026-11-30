package ee.praamid.gtfs.datasource.v1.praamid;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import ee.praamid.gtfs.datasource.v1.praamid.client.PraamidOnlineClient;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.StreamSupport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Stands in for the Praamid API over real HTTP, answering with the recorded response bodies in
 * {@code src/test/resources/praamid-mock}.
 *
 * <p>Only the bodies are canned: the application's own {@link PraamidOnlineClient} sends the
 * requests and parses the answers, exactly as it does against the live service.
 *
 * <ul>
 *   <li>{@code GET /online/directions} answers with {@code directions.json}</li>
 *   <li>{@code GET /online/events?direction=XX&...} answers with the events of
 *       {@code XX-events.json} that depart between {@code departure-date-from} and
 *       {@code departure-date-to} (both inclusive, on the agency's clock), as the API does: its
 *       {@code totalCount} is how many of the recorded events match, and at most
 *       {@value #PAGE_LIMIT} of them are answered. The other query parameters are not applied, and
 *       without both dates the file is answered as recorded.</li>
 * </ul>
 *
 * <p>Use with {@code @WithTestResource(MockPraamidApi.class)} on a {@code @QuarkusTest}.
 */
public class MockPraamidApi implements QuarkusTestResourceLifecycleManager {

  /** The most events the API answers for one request, however many match. */
  static final int PAGE_LIMIT = 100;

  private static final String MOCK_DATA = "/praamid-mock/";
  private static final ObjectMapper JSON = new JsonMapper();
  private static final DateTimeFormatter DTSTART =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ");
  private static final String CLIENT_URL =
      "quarkus.rest-client.\"" + PraamidOnlineClient.class.getName() + "\".url";
  private static final String CONFIGURATION_URL =
      "praamid-client.base-url";

  private HttpServer server;

  @Override
  public Map<String, String> start() {
    try {
      server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    } catch (IOException e) {
      throw new UncheckedIOException("Could not start the mock Praamid API", e);
    }
    server.createContext("/online/directions",
        exchange -> respond(exchange, "directions.json", UnaryOperator.identity()));
    server.createContext("/online/events", exchange -> respond(exchange,
        queryParam(exchange, "direction").map(code -> code + "-events.json").orElse(null),
        body -> eventsDeparting(body, queryDate(exchange, "departure-date-from"),
            queryDate(exchange, "departure-date-to"))));
    server.start();
    return Map.of(CLIENT_URL, "http://localhost:" + server.getAddress().getPort() + "/online",
        CONFIGURATION_URL, "http://localhost:" + server.getAddress().getPort() + "/online");
  }

  @Override
  public void stop() {
    if (server != null) {
      server.stop(0);
    }
  }

  private static void respond(HttpExchange exchange, String file, UnaryOperator<JsonNode> answer)
      throws IOException {
    try (exchange) {
      InputStream recorded = file == null || !"GET".equals(exchange.getRequestMethod())
          ? null
          : MockPraamidApi.class.getResourceAsStream(MOCK_DATA + file);
      if (recorded == null) {
        exchange.sendResponseHeaders(404, -1);
        return;
      }
      JsonNode body;
      try (recorded) {
        body = answer.apply(JSON.readTree(recorded));
      }
      try (OutputStream out = exchange.getResponseBody()) {
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, 0);
        JSON.writeValue(out, body);
      }
    }
  }

  /**
   * The recorded answer cut down to the events departing between two dates, both inclusive, as
   * the API answers a date range: {@code totalCount} counts every match, the items stop at
   * {@value #PAGE_LIMIT}. Without both dates, or without items, the answer is left as recorded.
   */
  private static JsonNode eventsDeparting(JsonNode recorded, LocalDate from, LocalDate to) {
    if (from == null || to == null || !(recorded.get("items") instanceof ArrayNode items)) {
      return recorded;
    }
    List<JsonNode> matching = StreamSupport.stream(items.spliterator(), false)
        .filter(event -> {
          LocalDate departure = departureDate(event);
          return !departure.isBefore(from) && !departure.isAfter(to);
        })
        .toList();
    ObjectNode answer = JSON.createObjectNode();
    answer.put("totalCount", matching.size());
    answer.putArray("items").addAll(matching.stream().limit(PAGE_LIMIT).toList());
    return answer;
  }

  private static LocalDate departureDate(JsonNode event) {
    return OffsetDateTime.parse(event.get("dtstart").asString(), DTSTART)
        .atZoneSameInstant(PraamidAgency.TIMEZONE)
        .toLocalDate();
  }

  private static LocalDate queryDate(HttpExchange exchange, String name) {
    return queryParam(exchange, name).map(LocalDate::parse).orElse(null);
  }

  private static Optional<String> queryParam(HttpExchange exchange, String name) {
    String query = exchange.getRequestURI().getRawQuery();
    if (query == null) {
      return Optional.empty();
    }
    return Arrays.stream(query.split("&"))
        .map(pair -> pair.split("=", 2))
        .filter(pair -> pair.length == 2
            && URLDecoder.decode(pair[0], StandardCharsets.UTF_8).equals(name))
        .map(pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8))
        .findFirst();
  }
}

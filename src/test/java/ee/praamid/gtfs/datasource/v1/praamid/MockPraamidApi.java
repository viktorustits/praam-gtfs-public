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
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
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
 *       {@value #PAGE_LIMIT} of them are answered. The other query parameters are not applied;
 *       without both dates the file is answered as recorded.</li>
 * </ul>
 *
 * <p>Every request is recorded, for {@link #requests()} and {@link #eventQueries()}.
 *
 * <p>The recording is a sample, not a whole timetable: each direction's file is one answer of
 * {@value #PAGE_LIMIT} events, the most the API gives, spread unevenly over the month.
 *
 * <p>Every answer carries the content security policy three times over, about 10 KB of headers,
 * as praamid.ee's do: more than the REST client accepts by default.
 *
 * <p>The recorded events depart from {@value #RECORDED_FROM_TEXT} on. A test of the current feed,
 * whose window starts today, passes the init arg {@value #STARTING_TODAY}: every event is then
 * moved by whole days so that the recording starts today, and the feed has sailings whenever the
 * test runs. With the init arg {@value #DOWN}, every request is answered {@code 503}, as by an
 * API that is down.
 *
 * <p>Use with {@code @WithTestResource(MockPraamidApi.class)} on a {@code @QuarkusTest}.
 */
public class MockPraamidApi implements QuarkusTestResourceLifecycleManager {

  /** The most events the API answers for one request, however many match. */
  static final int PAGE_LIMIT = 100;

  /** Init arg: {@code true} moves the recorded events so that they start today. */
  public static final String STARTING_TODAY = "starting-today";

  /** Init arg: {@code true} answers every request with {@code 503 Service Unavailable}. */
  public static final String DOWN = "down";

  private static final String RECORDED_FROM_TEXT = "2026-11-12";
  /** The first departure date among the recorded events. */
  public static final LocalDate RECORDED_FROM = LocalDate.parse(RECORDED_FROM_TEXT);

  /** One copy of the policy praamid.ee sends, about 3.3 KB; it sends three. */
  private static final String SECURITY_POLICY = "default-src 'self'; ".repeat(165);

  private static final String MOCK_DATA = "/praamid-mock/";
  private static final ObjectMapper JSON = new JsonMapper();
  private static final DateTimeFormatter DTSTART =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ");
  private static final String CLIENT_URL =
      "quarkus.rest-client.\"" + PraamidOnlineClient.class.getName() + "\".url";
  private static final String CONFIGURATION_URL =
      "praamid-client.base-url";

  /** Every request received, in order. */
  private static final List<Request> REQUESTS = new CopyOnWriteArrayList<>();

  private HttpServer server;
  /** How many days every recorded event is moved by; none unless {@value #STARTING_TODAY}. */
  private long shiftDays;
  /** Whether every request is answered {@code 503}: {@value #DOWN}. */
  private boolean down;

  /** A request received: its path, such as {@code /online/events}, and its decoded query. */
  public record Request(String path, Map<String, String> query) {
  }

  /** Every request received since {@link #clearRequests()}, in order. */
  public static List<Request> requests() {
    return List.copyOf(REQUESTS);
  }

  /** The query parameters of every events request received since {@link #clearRequests()}. */
  public static List<Map<String, String>> eventQueries() {
    return REQUESTS.stream()
        .filter(request -> request.path().equals("/online/events"))
        .map(Request::query)
        .toList();
  }

  public static void clearRequests() {
    REQUESTS.clear();
  }

  @Override
  public void init(Map<String, String> initArgs) {
    if (Boolean.parseBoolean(initArgs.get(STARTING_TODAY))) {
      shiftDays = ChronoUnit.DAYS.between(RECORDED_FROM, LocalDate.now(PraamidAgency.TIMEZONE));
    }
    down = Boolean.parseBoolean(initArgs.get(DOWN));
  }

  @Override
  public Map<String, String> start() {
    try {
      server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    } catch (IOException e) {
      throw new UncheckedIOException("Could not start the mock Praamid API", e);
    }
    server.createContext("/online/directions", exchange -> {
      record(exchange);
      respond(exchange, "directions.json", UnaryOperator.identity());
    });
    server.createContext("/online/events", exchange -> {
      Map<String, String> query = record(exchange);
      respond(exchange,
          Optional.ofNullable(query.get("direction")).map(code -> code + "-events.json").orElse(null),
          body -> eventsDeparting(shifted(body, shiftDays), date(query, "departure-date-from"),
              date(query, "departure-date-to")));
    });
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

  /** Records the request, handing back its query. */
  private static Map<String, String> record(HttpExchange exchange) {
    Map<String, String> query = queryParams(exchange);
    REQUESTS.add(new Request(exchange.getRequestURI().getPath(), query));
    return query;
  }

  private void respond(HttpExchange exchange, String file, UnaryOperator<JsonNode> answer)
      throws IOException {
    try (exchange) {
      exchange.getResponseHeaders().set("Content-Security-Policy", SECURITY_POLICY);
      exchange.getResponseHeaders().set("X-Content-Security-Policy", SECURITY_POLICY);
      exchange.getResponseHeaders().set("X-WebKit-CSP", SECURITY_POLICY);
      if (down) {
        exchange.sendResponseHeaders(503, -1);
        return;
      }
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
   * The recorded answer with every event moved by {@code days} on the agency's clock, so a
   * sailing keeps its local time of day. Without items, or with nothing to move, as recorded.
   */
  private static JsonNode shifted(JsonNode recorded, long days) {
    if (days == 0 || !(recorded.get("items") instanceof ArrayNode)) {
      return recorded;
    }
    JsonNode copy = recorded.deepCopy();
    for (JsonNode event : copy.get("items")) {
      for (String field : List.of("dtstart", "dtend")) {
        if (event.hasNonNull(field) && event instanceof ObjectNode moved) {
          moved.put(field, OffsetDateTime.parse(event.get(field).asString(), DTSTART)
              .atZoneSameInstant(PraamidAgency.TIMEZONE)
              .plusDays(days)
              .format(DTSTART));
        }
      }
    }
    return copy;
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

  private static LocalDate date(Map<String, String> query, String name) {
    return Optional.ofNullable(query.get(name)).map(LocalDate::parse).orElse(null);
  }

  /** The request's query parameters, decoded, in the order sent; the first of a repeated one. */
  private static Map<String, String> queryParams(HttpExchange exchange) {
    Map<String, String> params = new LinkedHashMap<>();
    String query = exchange.getRequestURI().getRawQuery();
    if (query == null) {
      return params;
    }
    for (String pair : query.split("&")) {
      String[] nameAndValue = pair.split("=", 2);
      if (nameAndValue.length == 2) {
        params.putIfAbsent(URLDecoder.decode(nameAndValue[0], StandardCharsets.UTF_8),
            URLDecoder.decode(nameAndValue[1], StandardCharsets.UTF_8));
      }
    }
    return params;
  }
}

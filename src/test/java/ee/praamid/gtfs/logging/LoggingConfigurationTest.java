package ee.praamid.gtfs.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.quarkus.test.junit.QuarkusTest;
import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.Test;

/**
 * The Logstash settings in application.properties: shipping is off unless asked for, the console
 * stays plain text despite quarkus-logging-json, and what is shipped is ECS JSON that the
 * pipeline in logstash/ (tcp input on 4560, json_lines codec) reads.
 */
@QuarkusTest
class LoggingConfigurationTest {

  private final Config config = ConfigProvider.getConfig();

  @Test
  void socketHandlerIsOffByDefault() {
    assertFalse(config.getValue("quarkus.log.socket.enabled", Boolean.class));
  }

  @Test
  void consoleStaysPlainText() {
    assertFalse(config.getValue("quarkus.log.console.json.enabled", Boolean.class));
  }

  @Test
  void socketSendsEcsJsonToLogstashTcpInput() {
    assertEquals("localhost:4560", config.getValue("quarkus.log.socket.endpoint", String.class));
    assertTrue(config.getValue("quarkus.log.socket.json.enabled", Boolean.class));
    assertEquals("ecs", config.getValue("quarkus.log.socket.json.log-format", String.class));
  }

  @Test
  void socketNeverBlocksTheApplication() {
    assertTrue(config.getValue("quarkus.log.socket.async.enabled", Boolean.class));
    assertEquals("discard", config.getValue("quarkus.log.socket.async.overflow", String.class));
  }
}

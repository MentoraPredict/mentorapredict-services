package ec.edu.mentora.platform.permission;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What is asked again and what stops the questions when identity-service fails. */
class IdentityPermissionsClientResilienceTest {
  private static final String NOTHING = "{\"grants\":[],\"denials\":[]}";

  /** The status of each next answer; 200 once they run out. */
  private final Queue<Integer> statuses = new ArrayDeque<>();

  private final AtomicInteger requests = new AtomicInteger();
  private final AtomicReference<String> path = new AtomicReference<>();
  private HttpServer server;
  private IdentityPermissionsClient identity;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/",
        exchange -> {
          requests.incrementAndGet();
          path.set(exchange.getRequestURI().getRawPath());
          Integer status = statuses.poll();
          byte[] body = NOTHING.getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(status == null ? 200 : status, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    server.start();
    identity = new IdentityPermissionsClient("http://localhost:" + server.getAddress().getPort());
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "/", "///", "/ "})
  void asksTheSameAddressWhateverSlashesEndIt(String ending) {
    String address = "http://localhost:" + server.getAddress().getPort() + ending;

    assertThat(new IdentityPermissionsClient(address).permissionsOf("token")).isPresent();
    assertThat(path).hasValue("/v1/me/permissions");
  }

  @Test
  void asksAgainWhenIdentityFailsOnce() {
    statuses.add(503);

    assertThat(identity.permissionsOf("token")).isPresent();
    assertThat(requests).hasValue(2);
  }

  @Test
  void stopsAskingAfterFiveFailedQueries() {
    for (int answer = 0; answer < 10; answer++) {
      statuses.add(503);
    }
    for (int query = 0; query < 5; query++) {
      assertThat(identity.permissionsOf("token")).isEmpty();
    }
    assertThat(requests).hasValue(10);

    // The circuit is open: nothing is asked, although identity-service would answer again.
    assertThat(identity.permissionsOf("token")).isEmpty();
    assertThat(requests).hasValue(10);
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 403, 404})
  void neitherRepeatsNorCountsARefusal(int refusal) {
    for (int query = 0; query < 8; query++) {
      statuses.add(refusal);
      assertThat(identity.permissionsOf("token")).isEmpty();
    }

    assertThat(requests).hasValue(8);
    assertThat(identity.permissionsOf("token")).isPresent();
  }
}

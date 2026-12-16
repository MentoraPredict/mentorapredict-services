package ec.edu.mentora.authz.infrastructure.keys;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What is downloaded again when the issuer fails. */
class HttpKeySetSourceTest {
  private final Queue<Integer> statuses = new ArrayDeque<>();
  private final AtomicInteger requests = new AtomicInteger();
  private final HttpKeySetSource source = new HttpKeySetSource();
  private HttpServer server;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/",
        exchange -> {
          requests.incrementAndGet();
          byte[] body = "keys".getBytes(StandardCharsets.UTF_8);
          Integer status = statuses.poll();
          exchange.sendResponseHeaders(status == null ? 200 : status, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  @Test
  void triesAgainWhenTheIssuerFailsOnce() throws IOException {
    statuses.add(503);

    assertThat(source.download(address())).isEqualTo("keys");
    assertThat(requests).hasValue(2);
  }

  @Test
  void givesUpAfterTwoAttempts() {
    statuses.addAll(List.of(500, 502, 200));

    assertThatThrownBy(() -> source.download(address()))
        .isInstanceOf(IOException.class)
        .hasMessageContaining("502");
    assertThat(requests).hasValue(2);
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 403, 404})
  void doesNotRepeatARefusedDownload(int status) {
    statuses.add(status);

    assertThatThrownBy(() -> source.download(address())).isInstanceOf(IOException.class);
    assertThat(requests).hasValue(1);
  }

  private URI address() {
    return URI.create(
        "http://"
            + server.getAddress().getAddress().getHostAddress()
            + ":"
            + server.getAddress().getPort());
  }
}

package ec.edu.mentora.authz.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.exception.SdkException;

/** The attempts and the waits of the SDK, against a server of this machine instead of AWS. */
class SecretsManagerSecretTest {
  /** The settings the SDK reads, pointed at the server with made up credentials. */
  private static final List<String> SETTINGS =
      List.of(
          "aws.endpointUrlSecretsManager", "aws.region", "aws.accessKeyId", "aws.secretAccessKey");

  private final AtomicInteger requests = new AtomicInteger();
  private final CountDownLatch released = new CountDownLatch(1);
  private boolean silent;
  private int status = 500;
  private HttpServer server;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/",
        exchange -> {
          requests.incrementAndGet();
          if (silent) {
            await();
          }
          byte[] body =
              "{\"__type\":\"ResourceNotFoundException\"}".getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(status, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    server.start();
    System.setProperty(
        SETTINGS.get(0),
        "http://"
            + server.getAddress().getAddress().getHostAddress()
            + ":"
            + server.getAddress().getPort());
    System.setProperty(SETTINGS.get(1), "us-east-1");
    System.setProperty(SETTINGS.get(2), "test");
    System.setProperty(SETTINGS.get(3), "test");
  }

  @AfterEach
  void stop() {
    released.countDown();
    server.stop(0);
    SETTINGS.forEach(System::clearProperty);
  }

  @Test
  void triesTwiceWhenSecretsManagerFails() {
    assertThatThrownBy(() -> new SecretsManagerSecret("secret").get())
        .isInstanceOf(SdkException.class);
    assertThat(requests).hasValue(2);
  }

  @Test
  void doesNotRepeatARefusedRead() {
    status = 400;

    assertThatThrownBy(() -> new SecretsManagerSecret("secret").get())
        .isInstanceOf(SdkException.class);
    assertThat(requests).hasValue(1);
  }

  @Test
  void givesUpWellBeforeTheGatewayDoes() {
    silent = true;
    long started = System.nanoTime();

    assertThatThrownBy(() -> new SecretsManagerSecret("secret").get())
        .isInstanceOf(SdkException.class);
    assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(5));
  }

  private void await() {
    try {
      // Bounded so a failure never hangs the build.
      released.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }
}

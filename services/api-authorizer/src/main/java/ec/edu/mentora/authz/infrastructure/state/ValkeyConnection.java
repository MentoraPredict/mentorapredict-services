package ec.edu.mentora.authz.infrastructure.state;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.api.StatefulRedisConnection;
import java.time.Duration;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** The connection to Valkey, opened when first needed and reused while the function stays warm. */
final class ValkeyConnection implements AutoCloseable {
  private static final Duration PATIENCE = Duration.ofSeconds(2);

  private final Supplier<String> url;
  private final RedisClient client = RedisClient.create();
  private @Nullable StatefulRedisConnection<String, String> open;

  ValkeyConnection(Supplier<String> url) {
    this.url = url;
    client.setOptions(
        ClientOptions.builder()
            .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
            .socketOptions(SocketOptions.builder().connectTimeout(PATIENCE).build())
            .build());
  }

  synchronized StatefulRedisConnection<String, String> get() {
    StatefulRedisConnection<String, String> connection = open;
    if (connection == null) {
      var address = RedisURI.create(url.get());
      address.setTimeout(PATIENCE);
      connection = client.connect(address);
      open = connection;
    }
    return connection;
  }

  /** Forgets a connection that failed, so the next call opens a new one. */
  synchronized void reset() {
    if (open != null) {
      open.close();
      open = null;
    }
  }

  @Override
  public void close() {
    reset();
    client.shutdown();
  }
}

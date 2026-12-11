package ec.edu.mentora.tenant.infrastructure.valkey;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.api.StatefulRedisConnection;
import java.time.Duration;
import org.jspecify.annotations.Nullable;

/**
 * One connection to Valkey, opened when first needed, so the service starts without it. While it is
 * down commands fail at once instead of waiting in a queue.
 */
public final class ValkeyConnection implements AutoCloseable {
  private static final Duration PATIENCE = Duration.ofSeconds(2);

  private final RedisClient client;
  private @Nullable StatefulRedisConnection<String, String> open;

  private ValkeyConnection(RedisURI address) {
    address.setTimeout(PATIENCE);
    client = RedisClient.create(address);
    client.setOptions(
        ClientOptions.builder()
            .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
            .socketOptions(SocketOptions.builder().connectTimeout(PATIENCE).build())
            .build());
  }

  /**
   * Prepares the connection to an address such as {@code rediss://:password@host:6379}.
   *
   * @throws IllegalStateException when the address is not valid; it does not repeat the address,
   *     which may carry a password
   */
  public static ValkeyConnection to(String url) {
    RedisURI address;
    try {
      address = RedisURI.create(url);
    } catch (IllegalArgumentException invalid) {
      throw new IllegalStateException("TEN_VALKEY_URL is not a valid Valkey address");
    }
    return new ValkeyConnection(address);
  }

  synchronized StatefulRedisConnection<String, String> get() {
    StatefulRedisConnection<String, String> connection = open;
    if (connection == null) {
      connection = client.connect();
      open = connection;
    }
    return connection;
  }

  @Override
  public void close() {
    client.shutdown();
  }
}

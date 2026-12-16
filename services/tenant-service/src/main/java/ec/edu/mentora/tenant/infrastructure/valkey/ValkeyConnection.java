package ec.edu.mentora.tenant.infrastructure.valkey;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisCommandExecutionException;
import io.lettuce.core.RedisException;
import io.lettuce.core.RedisURI;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import java.time.Duration;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * One connection to Valkey, opened when first needed, so the service starts without it. While it is
 * down commands fail at once instead of waiting in a queue, and after several failures it is not
 * tried for a while.
 */
public final class ValkeyConnection implements AutoCloseable {
  // Resilience (timeout): 2 s to connect and 2 s for each command.
  private static final Duration PATIENCE = Duration.ofSeconds(2);

  // Resilience (circuit breaker): opens when half of the last 10 calls (5 at least) failed, for
  // 5 s; then 2 calls try it. An error that Valkey answers is not a failure to reach it.
  private final CircuitBreaker breaker =
      CircuitBreaker.of(
          "tenant-valkey",
          CircuitBreakerConfig.custom()
              .slidingWindowSize(10)
              .minimumNumberOfCalls(5)
              .failureRateThreshold(50)
              .waitDurationInOpenState(Duration.ofSeconds(5))
              .permittedNumberOfCallsInHalfOpenState(2)
              .recordException(
                  failure ->
                      failure instanceof RedisException
                          && !(failure instanceof RedisCommandExecutionException))
              .build());

  private final RedisClient client;
  private @Nullable StatefulRedisConnection<String, String> open;

  private ValkeyConnection(RedisURI address) {
    // Resilience (timeout): of each command and of the connection.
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

  /**
   * Runs a command through the circuit breaker.
   *
   * @throws RedisException also while the circuit is open, without reaching Valkey
   */
  <T> @Nullable T call(Function<RedisCommands<String, String>, T> command) {
    return guarded(() -> command.apply(get().sync()));
  }

  <T> T guarded(Supplier<T> exchange) {
    try {
      // Resilience (circuit breaker): every command, with the opening of the connection.
      return breaker.executeSupplier(exchange);
    } catch (CallNotPermittedException open) {
      throw new RedisException("Valkey calls are paused: the circuit breaker is open", open);
    }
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

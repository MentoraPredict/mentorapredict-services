package ec.edu.mentora.platform.authorization;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.KeyValue;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisCommandExecutionException;
import io.lettuce.core.RedisException;
import io.lettuce.core.RedisURI;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.api.StatefulRedisConnection;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Reads the five keys of a token from Valkey with one command. The connection is opened when first
 * needed, so the service starts without Valkey; while it is down commands fail at once instead of
 * waiting in a queue, and after several failures it is not tried for a while.
 */
final class ValkeyAuthorizationStateStore implements AuthorizationStateStore, AutoCloseable {
  private static final String PREFIX = "mp:authz:v1:";

  // Resilience (timeout): 2 s to connect and 2 s for each command.
  private static final Duration PATIENCE = Duration.ofSeconds(2);

  // Resilience (circuit breaker): opens when half of the last 10 calls (5 at least) failed, for 5
  // s;
  // then 2 calls try it. An error that Valkey answers is not a failure to reach it.
  private final CircuitBreaker breaker =
      CircuitBreaker.of(
          "authorization-state-valkey",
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
  private volatile @Nullable StatefulRedisConnection<String, String> open;

  private ValkeyAuthorizationStateStore(RedisURI address) {
    address.setTimeout(PATIENCE);
    client = RedisClient.create(address);
    client.setOptions(
        ClientOptions.builder()
            .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
            .socketOptions(SocketOptions.builder().connectTimeout(PATIENCE).build())
            .build());
  }

  /**
   * Prepares the store for an address such as {@code rediss://:password@host:6379}.
   *
   * @throws IllegalStateException when the address is not valid; it does not repeat the address,
   *     which may carry a password
   */
  static ValkeyAuthorizationStateStore to(String url) {
    RedisURI address;
    try {
      address = RedisURI.create(url);
    } catch (IllegalArgumentException invalid) {
      throw new IllegalStateException(
          "mentora.authorization-state.valkey-url is not a valid Valkey address");
    }
    return new ValkeyAuthorizationStateStore(address);
  }

  @Override
  public AuthorizationState read(UUID institutionId, UUID subject, String sessionId) {
    String[] keys = {
      PREFIX + "revocations:ready",
      PREFIX + "installation",
      PREFIX + "revoked:user:" + institutionId + ":" + subject,
      PREFIX + "revoked:session:" + institutionId + ":" + sessionId,
      PREFIX + "institution:" + institutionId
    };
    try {
      // Resilience (circuit breaker): the read of each request, with the opening of the connection.
      return breaker.executeSupplier(() -> fetch(keys));
    } catch (RedisException | CallNotPermittedException unavailable) {
      throw new AuthorizationStateUnavailableException(
          "The authorization state could not be read", unavailable);
    }
  }

  private AuthorizationState fetch(String[] keys) {
    List<KeyValue<String, String>> values = connection().sync().mget(keys);
    return new AuthorizationState(
        value(values, 0), value(values, 1), value(values, 2), value(values, 3), value(values, 4));
  }

  private static @Nullable String value(List<KeyValue<String, String>> values, int position) {
    KeyValue<String, String> entry = values.get(position);
    return entry.hasValue() ? entry.getValue() : null;
  }

  private StatefulRedisConnection<String, String> connection() {
    StatefulRedisConnection<String, String> current = open;
    return current != null ? current : connect();
  }

  private synchronized StatefulRedisConnection<String, String> connect() {
    StatefulRedisConnection<String, String> current = open;
    if (current == null) {
      current = client.connect();
      open = current;
    }
    return current;
  }

  @Override
  public void close() {
    client.shutdown();
  }
}

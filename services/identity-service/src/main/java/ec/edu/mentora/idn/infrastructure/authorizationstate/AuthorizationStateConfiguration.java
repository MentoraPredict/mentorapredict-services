package ec.edu.mentora.idn.infrastructure.authorizationstate;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.authorizationstate.PublishAuthorizationState;
import ec.edu.mentora.idn.application.port.in.authorizationstate.PublishAuthorizationStateUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.application.port.out.authorizationstate.AuthorizationStatePort;
import ec.edu.mentora.idn.domain.session.UserSession.EndedSession;
import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation.UserRevocation;
import ec.edu.mentora.idn.infrastructure.persistence.InstitutionJdbc;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcRecentRevocations;
import ec.edu.mentora.platform.tenant.TenantContext;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisCommandExecutionException;
import io.lettuce.core.RedisException;
import io.lettuce.core.RedisURI;
import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Wires the publication of the authorization state, off unless it is enabled. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
    name = "mentora.authorization-state.publication.enabled",
    havingValue = "true")
@EnableScheduling
class AuthorizationStateConfiguration {

  @Bean
  ValkeyConnection publicationValkey(
      @Value("${mentora.authorization-state.valkey-url}") String url) {
    return ValkeyConnection.to(url);
  }

  @Bean
  @DependsOnDatabaseInitialization
  AuthorizationStatePublisher authorizationStatePublisher(
      ValkeyConnection valkey,
      InstitutionJdbc db,
      Clock clock,
      ReadInstallationUseCase installation) {
    var publication =
        new PublishAuthorizationState(
            new JdbcRecentRevocations(db), new ValkeyAuthorizationState(valkey), clock);
    return new AuthorizationStatePublisher(publication, installation.institutionId());
  }

  /** Publishes the authorization state over and over; a failure is retried on the next turn. */
  static final class AuthorizationStatePublisher {
    private static final Logger LOG = LoggerFactory.getLogger(AuthorizationStatePublisher.class);
    private final PublishAuthorizationStateUseCase publication;
    private final UUID institutionId;
    private boolean failing;

    AuthorizationStatePublisher(PublishAuthorizationStateUseCase publication, UUID institutionId) {
      this.publication = publication;
      this.institutionId = institutionId;
    }

    /** A failure repeats on every turn, so it is written once until publishing works again. */
    @Scheduled(fixedDelayString = "${mentora.authorization-state.publication.delay-ms:1000}")
    public void publishOnSchedule() {
      try {
        publish();
        if (failing) {
          failing = false;
          LOG.info("The authorization state is published again");
        }
      } catch (ServiceUnavailableException unavailable) {
        if (!failing) {
          failing = true;
          LOG.error(
              "The authorization state is not published, retrying: reason={}",
              unavailable.getMessage(),
              unavailable);
        }
      }
    }

    public void publish() {
      TenantContext.set(institutionId);
      try {
        publication.execute(institutionId);
      } finally {
        TenantContext.clear();
      }
    }
  }

  /**
   * Writes the keys of the authorization state contract with one script, which Valkey runs as a
   * whole: the mark never appears without the state it vouches for.
   */
  static final class ValkeyAuthorizationState implements AuthorizationStatePort {
    private static final String PREFIX = "mp:authz:v1:";

    // KEYS: installation, mark, one per user, then one per session. ARGV: identifier, number of
    // users, moment and expiry per user, then expiry per session.
    private static final String PUBLISH =
        """
        redis.call('SET', KEYS[1], ARGV[1])
        local users = tonumber(ARGV[2])
        for key = 3, 2 + users do
          local moment = ARGV[2 * key - 3]
          local current = tonumber(redis.call('GET', KEYS[key]) or '')
          if current == nil or current < tonumber(moment) then
            redis.call('SET', KEYS[key], moment, 'EXAT', ARGV[2 * key - 2])
          end
        end
        for key = 3 + users, #KEYS do
          redis.call('SET', KEYS[key], '1', 'EXAT', ARGV[key + users])
        end
        redis.call('SET', KEYS[2], '1')
        return 1
        """;

    private final ValkeyConnection valkey;

    ValkeyAuthorizationState(ValkeyConnection valkey) {
      this.valkey = valkey;
    }

    @Override
    public void publish(
        UUID institutionId,
        List<UserRevocation> revocations,
        List<EndedSession> sessions,
        Duration kept) {
      List<String> keys = new ArrayList<>();
      List<String> values = new ArrayList<>();
      keys.add(PREFIX + "installation");
      keys.add(PREFIX + "revocations:ready");
      values.add(institutionId.toString());
      values.add(Integer.toString(revocations.size()));
      for (UserRevocation user : revocations) {
        var moment = user.revocation().revokedBefore();
        keys.add(PREFIX + "revoked:user:" + institutionId + ":" + user.userId());
        values.add(Long.toString(moment.getEpochSecond()));
        values.add(Long.toString(moment.plus(kept).getEpochSecond()));
      }
      for (EndedSession session : sessions) {
        keys.add(PREFIX + "revoked:session:" + institutionId + ":" + session.sessionId());
        values.add(Long.toString(session.endedAt().plus(kept).getEpochSecond()));
      }
      try {
        // Resilience (circuit breaker): the publication of the state.
        valkey.call(
            commands ->
                commands.eval(
                    PUBLISH,
                    ScriptOutputType.INTEGER,
                    keys.toArray(String[]::new),
                    values.toArray(String[]::new)));
      } catch (RedisException unavailable) {
        throw new ServiceUnavailableException(
            "The authorization state could not be written", unavailable);
      }
    }
  }

  /**
   * One connection to Valkey, opened when first needed, so the service starts without it. While it
   * is down commands fail at once instead of waiting in a queue, and after several failures it is
   * not tried for a while.
   */
  static final class ValkeyConnection implements AutoCloseable {
    // Resilience (timeout): 2 s to connect and 2 s for each command.
    private static final Duration PATIENCE = Duration.ofSeconds(2);

    // Resilience (circuit breaker): opens when half of the last 10 calls (5 at least) failed, for
    // 5 s; then 2 calls try it. An error that Valkey answers is not a failure to reach it.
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
    static ValkeyConnection to(String url) {
      RedisURI address;
      try {
        address = RedisURI.create(url);
      } catch (IllegalArgumentException invalid) {
        throw new IllegalStateException("IDN_VALKEY_URL is not a valid Valkey address");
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
}

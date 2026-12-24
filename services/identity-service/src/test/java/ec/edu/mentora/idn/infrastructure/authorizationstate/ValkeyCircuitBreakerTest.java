package ec.edu.mentora.idn.infrastructure.authorizationstate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.infrastructure.authorizationstate.AuthorizationStateConfiguration.ValkeyAuthorizationState;
import ec.edu.mentora.idn.infrastructure.authorizationstate.AuthorizationStateConfiguration.ValkeyConnection;
import io.lettuce.core.RedisCommandExecutionException;
import io.lettuce.core.RedisConnectionException;
import io.lettuce.core.RedisException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** When Valkey stops being tried. No Valkey is needed: the failures are made up. */
class ValkeyCircuitBreakerTest {
  private final AtomicInteger calls = new AtomicInteger();

  @Test
  void stopsTryingAfterFiveFailures() {
    try (var valkey = ValkeyConnection.to("redis://localhost:1")) {
      for (int call = 0; call < 5; call++) {
        fail(valkey, new RedisConnectionException("down"));
      }

      assertThatThrownBy(() -> valkey.guarded(calls::incrementAndGet))
          .isInstanceOf(RedisException.class)
          .hasMessageContaining("circuit breaker");
      assertThat(calls).hasValue(5);
      // The publication fails with what its caller already handles.
      var state = new ValkeyAuthorizationState(valkey);
      assertThatThrownBy(
              () -> state.publish(UUID.randomUUID(), List.of(), List.of(), Duration.ofSeconds(1)))
          .isInstanceOf(ServiceUnavailableException.class);
    }
  }

  @Test
  void doesNotCountAnErrorThatValkeyAnswers() {
    try (var valkey = ValkeyConnection.to("redis://localhost:1")) {
      for (int call = 0; call < 8; call++) {
        fail(valkey, new RedisCommandExecutionException("WRONGTYPE"));
      }

      assertThat(calls).hasValue(8);
    }
  }

  private void fail(ValkeyConnection valkey, RedisException failure) {
    assertThatThrownBy(
            () ->
                valkey.guarded(
                    () -> {
                      calls.incrementAndGet();
                      throw failure;
                    }))
        .isSameAs(failure);
  }
}

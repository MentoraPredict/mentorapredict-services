package ec.edu.mentora.platform.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AuthorizationStateAutoConfigurationTest {
  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(AuthorizationStateAutoConfiguration.class));

  @Test
  void isOnWithoutAnyProperty() {
    runner.run(
        context -> {
          assertThat(context).hasSingleBean(TokenStateProtection.class);
          assertThat(context).hasSingleBean(AuthorizationStateStore.class);
        });
  }

  @Test
  void readsNothingFromValkeyWhenItIsTurnedOff() {
    runner
        .withPropertyValues("mentora.authorization-state.enabled=false")
        .run(
            context -> {
              assertThat(context).hasSingleBean(TokenStateProtection.class);
              assertThat(context).doesNotHaveBean(AuthorizationStateStore.class);
            });
  }

  @Test
  void refusesAnAddressWithoutRepeatingIt() {
    assertThatThrownBy(() -> ValkeyAuthorizationStateStore.to("http://:secret@host"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageNotContaining("secret");
  }

  @Test
  void failsClosedWhileValkeyDoesNotAnswer() {
    try (ValkeyAuthorizationStateStore store =
        ValkeyAuthorizationStateStore.to("redis://127.0.0.1:1")) {
      // Past the first calls the circuit breaker is open and answers the same without trying.
      for (int call = 0; call < 8; call++) {
        assertThatThrownBy(() -> store.read(UUID.randomUUID(), UUID.randomUUID(), "session"))
            .isInstanceOf(AuthorizationStateUnavailableException.class);
      }
    }
  }
}

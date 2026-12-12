package ec.edu.mentora.authz.infrastructure.state;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import ec.edu.mentora.authz.domain.decision.StoredState;
import ec.edu.mentora.authz.domain.token.AccessToken;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

/** The keys of the authorizer contract read from a real Valkey. */
class ValkeyStoredStateIT {
  private static final GenericContainer<?> VALKEY =
      new GenericContainer<>("valkey/valkey:8-alpine").withExposedPorts(6379);

  private final AccessToken token =
      new AccessToken(UUID.randomUUID(), UUID.randomUUID(), "session-1", "token", "key", 0);
  private final String institution = token.institutionId().toString();

  @BeforeAll
  static void startValkey() {
    VALKEY.start();
  }

  @AfterAll
  static void stopValkey() {
    VALKEY.stop();
  }

  @BeforeEach
  void empty() throws IOException, InterruptedException {
    cli("flushall");
  }

  @Test
  void readsTheKeysOfTheContract() throws IOException, InterruptedException {
    cli("set", "mp:authz:v1:revocations:ready", "1");
    cli("set", "mp:authz:v1:installation", institution);
    cli("set", "mp:authz:v1:revoked:user:" + institution + ":" + token.subject(), "1800000000");
    cli("set", "mp:authz:v1:revoked:session:" + institution + ":session-1", "1");
    cli("set", "mp:authz:v1:institution:" + institution, "ACTIVE");

    try (var state = new ValkeyStoredState(ValkeyStoredStateIT::url)) {
      assertThat(state.read(token))
          .isEqualTo(new StoredState("1", institution, "1800000000", "1", "ACTIVE"));
    }
  }

  @Test
  void reportsMissingKeysAsAbsent() {
    try (var state = new ValkeyStoredState(ValkeyStoredStateIT::url)) {
      assertThat(state.read(token)).isEqualTo(new StoredState(null, null, null, null, null));
    }
  }

  @Test
  void readsAgainAfterLosingTheConnection() throws IOException, InterruptedException {
    try (var state = new ValkeyStoredState(ValkeyStoredStateIT::url)) {
      state.read(token);
      cli("client", "kill", "type", "normal");
      cli("set", "mp:authz:v1:revocations:ready", "1");

      assertThat(state.read(token).ready()).isEqualTo("1");
    }
  }

  @Test
  void isUnavailableWhenValkeyDoesNotAnswer() {
    try (var state = new ValkeyStoredState(() -> "redis://localhost:1")) {
      assertThatThrownBy(() -> state.read(token))
          .isInstanceOfSatisfying(
              RefusalException.class,
              refused -> assertThat(refused.reason()).isEqualTo(Reason.STATE_UNAVAILABLE));
    }
  }

  private static String url() {
    return "redis://" + VALKEY.getHost() + ":" + VALKEY.getMappedPort(6379);
  }

  private static void cli(String... command) throws IOException, InterruptedException {
    String[] line = new String[command.length + 1];
    line[0] = "valkey-cli";
    System.arraycopy(command, 0, line, 1, command.length);
    VALKEY.execInContainer(line);
  }
}

package ec.edu.mentora.idn.infrastructure.authorizationstate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.session.UserSession.EndedSession;
import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation;
import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation.UserRevocation;
import ec.edu.mentora.idn.infrastructure.authorizationstate.AuthorizationStateConfiguration.ValkeyAuthorizationState;
import ec.edu.mentora.idn.infrastructure.authorizationstate.AuthorizationStateConfiguration.ValkeyConnection;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

/** The keys of the authorization state contract in a real Valkey. */
class ValkeyAuthorizationStateIT {
  private static final GenericContainer<?> VALKEY =
      new GenericContainer<>("valkey/valkey:8-alpine").withExposedPorts(6379);
  private static final Duration KEPT = Duration.ofMinutes(10);
  private static final String INSTALLATION = "mp:authz:v1:installation";
  private static final String READY = "mp:authz:v1:revocations:ready";

  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final String revoked = "mp:authz:v1:revoked:user:" + institution + ":" + user;
  private final Instant now = Instant.ofEpochSecond(Instant.now().getEpochSecond());

  @BeforeAll
  static void startValkey() {
    VALKEY.start();
  }

  @AfterAll
  static void stopValkey() {
    VALKEY.stop();
  }

  @BeforeEach
  void loseTheData() throws IOException, InterruptedException {
    cli("flushall");
  }

  @Test
  void writesTheInstallationTheMarkAndTheRevocations() throws IOException, InterruptedException {
    publish(revocationAt(now));

    assertThat(cli("get", INSTALLATION)).isEqualTo(institution.toString());
    assertThat(cli("get", READY)).isEqualTo("1");
    assertThat(cli("get", revoked)).isEqualTo(Long.toString(now.getEpochSecond()));
    assertThat(Long.parseLong(cli("ttl", revoked))).isBetween(1L, KEPT.toSeconds());
  }

  @Test
  void writesEachEndedSessionUntilItsTokensHaveExpired() throws IOException, InterruptedException {
    UUID session = UUID.randomUUID();
    String ended = "mp:authz:v1:revoked:session:" + institution + ":" + session;

    try (var valkey = ValkeyConnection.to(url())) {
      new ValkeyAuthorizationState(valkey)
          .publish(
              institution,
              List.of(revocationAt(now)),
              List.of(new EndedSession(session, now)),
              KEPT);
    }

    assertThat(cli("get", ended)).isEqualTo("1");
    assertThat(Long.parseLong(cli("ttl", ended))).isBetween(1L, KEPT.toSeconds());
    assertThat(cli("get", revoked)).isEqualTo(Long.toString(now.getEpochSecond()));
  }

  @Test
  void neverReplacesARevocationWithAnEarlierMoment() throws IOException, InterruptedException {
    publish(revocationAt(now));

    publish(revocationAt(now.minusSeconds(60)));

    assertThat(cli("get", revoked)).isEqualTo(Long.toString(now.getEpochSecond()));
  }

  @Test
  void fillsAValkeyThatLostItsData() throws IOException, InterruptedException {
    publish(revocationAt(now));
    cli("flushall");

    publish(revocationAt(now));

    assertThat(cli("get", READY)).isEqualTo("1");
    assertThat(cli("get", revoked)).isEqualTo(Long.toString(now.getEpochSecond()));
  }

  @Test
  void reportsThatValkeyDoesNotAnswer() {
    try (var nowhere = ValkeyConnection.to("redis://localhost:1")) {
      var state = new ValkeyAuthorizationState(nowhere);

      assertThatThrownBy(() -> state.publish(institution, List.of(), List.of(), KEPT))
          .isInstanceOf(ServiceUnavailableException.class);
    }
  }

  @Test
  void doesNotRepeatAnInvalidAddress() {
    assertThatThrownBy(() -> ValkeyConnection.to("not-an-address-with-secret"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageNotContaining("secret");
  }

  private UserRevocation revocationAt(Instant moment) {
    return new UserRevocation(user, new SessionRevocation(moment));
  }

  private void publish(UserRevocation revocation) {
    try (var valkey = ValkeyConnection.to(url())) {
      new ValkeyAuthorizationState(valkey)
          .publish(institution, List.of(revocation), List.of(), KEPT);
    }
  }

  private static String url() {
    return "redis://" + VALKEY.getHost() + ":" + VALKEY.getMappedPort(6379);
  }

  private static String cli(String... command) throws IOException, InterruptedException {
    String[] line = new String[command.length + 1];
    line[0] = "valkey-cli";
    System.arraycopy(command, 0, line, 1, command.length);
    return VALKEY.execInContainer(line).getStdout().trim();
  }
}

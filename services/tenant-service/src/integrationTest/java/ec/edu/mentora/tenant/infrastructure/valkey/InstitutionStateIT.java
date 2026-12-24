package ec.edu.mentora.tenant.infrastructure.valkey;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;

/** The keys of the authorization state contract in a real Valkey. */
class InstitutionStateIT {
  private static final GenericContainer<?> VALKEY =
      new GenericContainer<>("valkey/valkey:8-alpine").withExposedPorts(6379);

  private final UUID institution = UUID.randomUUID();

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
  void writesTheStateOfTheInstitutionWithoutExpiry() throws IOException, InterruptedException {
    try (var valkey = ValkeyConnection.to(url())) {
      var state = new ValkeyInstitutionState(valkey);

      state.publish(institution, InstitutionStatus.ACTIVE);
      assertThat(cli("get", "mp:authz:v1:institution:" + institution)).isEqualTo("ACTIVE");
      assertThat(cli("ttl", "mp:authz:v1:institution:" + institution)).isEqualTo("-1");

      state.publish(institution, InstitutionStatus.SUSPENDED);
      assertThat(cli("get", "mp:authz:v1:institution:" + institution)).isEqualTo("SUSPENDED");
    }
  }

  @Test
  void readsTheInstallationThatIdentityWrites() throws IOException, InterruptedException {
    try (var valkey = ValkeyConnection.to(url())) {
      var source = new ValkeyInstallationSource(valkey);
      assertThat(source.installationId()).isEmpty();

      cli("set", "mp:authz:v1:installation", institution.toString());
      assertThat(source.installationId()).contains(institution);

      cli("set", "mp:authz:v1:installation", "not-an-id");
      assertThatThrownBy(source::installationId).isInstanceOf(ServiceUnavailableException.class);
    }
  }

  @Test
  void reportsUnavailableWhenValkeyIsDown() {
    try (var valkey = ValkeyConnection.to("redis://localhost:1")) {
      var state = new ValkeyInstitutionState(valkey);

      assertThatThrownBy(() -> state.publish(institution, InstitutionStatus.ACTIVE))
          .isInstanceOf(ServiceUnavailableException.class);
    }
  }

  private static String url() {
    return "redis://" + VALKEY.getHost() + ":" + VALKEY.getMappedPort(6379);
  }

  private static String cli(String... arguments) throws IOException, InterruptedException {
    String[] command = new String[arguments.length + 1];
    command[0] = "valkey-cli";
    System.arraycopy(arguments, 0, command, 1, arguments.length);
    ExecResult result = VALKEY.execInContainer(command);
    return result.getStdout().strip();
  }
}

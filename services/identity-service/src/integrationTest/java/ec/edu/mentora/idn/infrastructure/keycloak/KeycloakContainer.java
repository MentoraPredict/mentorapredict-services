package ec.edu.mentora.idn.infrastructure.keycloak;

import java.net.URI;
import java.time.Duration;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/** A throwaway Keycloak that imports the same realm file as the local environment. */
final class KeycloakContainer implements AutoCloseable {
  /** Keep in line with the Keycloak image of compose.yml. */
  private static final String IMAGE =
      "quay.io/keycloak/keycloak@sha256:b12c63c23040beff917078db3d32acfefae21383dc96362cd4b47dd7a9e3ec43";

  /** Administrator of this throwaway container only. */
  static final String ADMIN = "test-only-admin";

  private final GenericContainer<?> container =
      new GenericContainer<>(DockerImageName.parse(IMAGE))
          .withCommand("start-dev", "--import-realm")
          .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", ADMIN)
          .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", ADMIN)
          .withEnv("KC_HEALTH_ENABLED", "true")
          .withCopyFileToContainer(
              MountableFile.forHostPath("../../infra/local/keycloak/mentora-realm.json"),
              "/opt/keycloak/data/import/mentora-realm.json")
          .withExposedPorts(8080, 9000)
          .waitingFor(
              Wait.forHttp("/health/ready")
                  .forPort(9000)
                  .withStartupTimeout(Duration.ofMinutes(5)));

  KeycloakContainer() {
    container.start();
  }

  URI url() {
    return URI.create("http://" + container.getHost() + ":" + container.getMappedPort(8080));
  }

  @Override
  public void close() {
    container.stop();
  }
}

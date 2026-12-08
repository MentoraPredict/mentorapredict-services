package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConnectionCheckPort;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSecretProtectionPort;
import ec.edu.mentora.idn.application.port.out.provider.StoredKeycloakConfiguration;
import ec.edu.mentora.idn.domain.access.KeycloakCredentials;
import ec.edu.mentora.idn.domain.access.KeycloakProblem;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;

/** Completes what an administrator proposes and verifies it. */
@UseCase
public final class KeycloakProposals {
  private final KeycloakConfigurationStorePort store;
  private final ProviderSecretProtectionPort protection;
  private final KeycloakConnectionCheckPort connections;

  public KeycloakProposals(
      KeycloakConfigurationStorePort store,
      ProviderSecretProtectionPort protection,
      KeycloakConnectionCheckPort connections) {
    this.store = store;
    this.protection = protection;
    this.connections = connections;
  }

  Checked check(UUID institutionId, KeycloakCredentials proposed) {
    if (!connections.permits(proposed.connection())) {
      return new Checked(proposed, Optional.of(KeycloakProblem.ADDRESS_NOT_ALLOWED));
    }
    String secret =
        proposed.secret().isBlank() ? stored(institutionId, proposed) : proposed.secret();
    if (secret.isEmpty()) {
      return new Checked(proposed, Optional.of(KeycloakProblem.SECRET_REQUIRED));
    }
    KeycloakCredentials complete = new KeycloakCredentials(proposed.connection(), secret);
    return new Checked(complete, connections.check(complete));
  }

  /** How many accounts of the institution that Keycloak does not have. */
  int stoppedBy(UUID institutionId, KeycloakCredentials verified) {
    var linked = store.linkedSubjects(institutionId);
    return linked.isEmpty() ? 0 : connections.absent(verified, linked);
  }

  void keep(UUID institutionId, KeycloakCredentials verified) {
    store.save(
        institutionId,
        new StoredKeycloakConfiguration(
            verified.connection(), protection.protect(institutionId, verified.secret())));
  }

  /** The stored secret is never sent to an address it was not saved for. */
  private String stored(UUID institutionId, KeycloakCredentials proposed) {
    return store
        .find(institutionId)
        .filter(saved -> saved.connection().baseUrl().equals(proposed.connection().baseUrl()))
        .map(saved -> protection.recover(institutionId, saved.protectedSecret()))
        .orElse("");
  }

  record Checked(KeycloakCredentials credentials, Optional<KeycloakProblem> problem) {}
}

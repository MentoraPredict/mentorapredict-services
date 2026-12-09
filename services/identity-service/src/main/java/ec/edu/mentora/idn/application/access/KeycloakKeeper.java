package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.out.provider.InstallationKeycloakPort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSecretProtectionPort;
import ec.edu.mentora.idn.application.port.out.provider.StoredKeycloakConfiguration;
import ec.edu.mentora.idn.domain.access.KeycloakCredentials;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Applies an accepted change and writes down who made it and what changed. */
@UseCase
public final class KeycloakKeeper {
  private final KeycloakConfigurationStorePort store;
  private final ProviderSecretProtectionPort protection;
  private final InstallationKeycloakPort installation;

  public KeycloakKeeper(
      KeycloakConfigurationStorePort store,
      ProviderSecretProtectionPort protection,
      InstallationKeycloakPort installation) {
    this.store = store;
    this.protection = protection;
    this.installation = installation;
  }

  /**
   * Stores a verified configuration.
   *
   * @param proposed what the administrator sent, to know whether the secret was written again
   */
  void keep(
      UUID institutionId,
      KeycloakCredentials proposed,
      KeycloakCredentials verified,
      UUID authorId) {
    var previous =
        store.find(institutionId).map(StoredKeycloakConfiguration::connection).orElse(null);
    var changes = verified.connection().changesFrom(previous, !proposed.secret().isBlank());
    store.save(
        institutionId,
        new StoredKeycloakConfiguration(
            verified.connection(), protection.protect(institutionId, verified.secret())),
        HistoryRecord.keycloakSaved(institutionId, authorId, changes));
  }

  void discard(UUID institutionId, StoredKeycloakConfiguration saved, UUID authorId) {
    var changes = installation.credentials().connection().changesFrom(saved.connection(), false);
    store.discard(institutionId, HistoryRecord.keycloakRestored(institutionId, authorId, changes));
  }
}

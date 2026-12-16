package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.KeycloakConfigurationUseCase;
import ec.edu.mentora.idn.application.port.out.provider.InstallationKeycloakPort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort.StoredKeycloakConfiguration;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConnectionCheckPort;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSecretProtectionPort;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakProblem;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads, verifies, stores and restores the Keycloak of an institution. A change is applied only
 * after it is verified, and it writes down who made it and what changed.
 */
@UseCase
public final class ManageKeycloakConfiguration implements KeycloakConfigurationUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(ManageKeycloakConfiguration.class);
  private final KeycloakConfigurationStorePort store;
  private final ProviderSecretProtectionPort protection;
  private final KeycloakConnectionCheckPort connections;
  private final InstallationKeycloakPort installation;

  public ManageKeycloakConfiguration(
      KeycloakConfigurationStorePort store,
      ProviderSecretProtectionPort protection,
      KeycloakConnectionCheckPort connections,
      InstallationKeycloakPort installation) {
    this.store = store;
    this.protection = protection;
    this.connections = connections;
    this.installation = installation;
  }

  @Override
  public Optional<KeycloakConnection> read(UUID institutionId) {
    return store.find(institutionId).map(StoredKeycloakConfiguration::connection);
  }

  @Override
  public ChangeResult test(UUID institutionId, KeycloakCredentials proposed) {
    return check(institutionId, proposed)
        .problem()
        .<ChangeResult>map(ChangeResult.Refused::new)
        .orElseGet(ChangeResult.Accepted::new);
  }

  @Override
  public ChangeResult save(
      UUID institutionId, KeycloakCredentials proposed, boolean confirmed, UUID authorId) {
    Checked checked = check(institutionId, proposed);
    var problem = checked.problem();
    if (problem.isPresent()) {
      LOG.warn("Keycloak configuration refused: reason={} authorId={}", problem.get(), authorId);
      return new ChangeResult.Refused(problem.get());
    }
    int stopping = confirmed ? 0 : stoppedBy(institutionId, checked.credentials());
    if (stopping > 0) {
      return new ChangeResult.ConfirmationNeeded(stopping);
    }
    keep(institutionId, proposed, checked.credentials(), authorId);
    return new ChangeResult.Accepted();
  }

  @Override
  public ChangeResult restore(UUID institutionId, boolean confirmed, UUID authorId) {
    var saved = store.find(institutionId);
    if (saved.isEmpty()) {
      return new ChangeResult.Accepted();
    }
    int stopping = confirmed ? 0 : stoppedByOriginal(institutionId);
    if (stopping > 0) {
      return new ChangeResult.ConfirmationNeeded(stopping);
    }
    var changes =
        installation.credentials().connection().changesFrom(saved.get().connection(), false);
    store.discard(institutionId, HistoryRecord.keycloakRestored(institutionId, authorId, changes));
    LOG.info("Keycloak configuration restored: authorId={}", authorId);
    return new ChangeResult.Accepted();
  }

  /** Completes what an administrator proposes and verifies it. */
  private Checked check(UUID institutionId, KeycloakCredentials proposed) {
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
  private int stoppedBy(UUID institutionId, KeycloakCredentials verified) {
    var linked = store.linkedSubjects(institutionId);
    return linked.isEmpty() ? 0 : connections.absent(verified, linked);
  }

  /** When the original Keycloak cannot be examined, no account can be promised to keep working. */
  private int stoppedByOriginal(UUID institutionId) {
    var linked = store.linkedSubjects(institutionId);
    if (linked.isEmpty()) {
      return 0;
    }
    var original = installation.credentials();
    return connections.check(original).isPresent()
        ? linked.size()
        : connections.absent(original, linked);
  }

  /** The stored secret is never sent to an address it was not saved for. */
  private String stored(UUID institutionId, KeycloakCredentials proposed) {
    return store
        .find(institutionId)
        .filter(saved -> saved.connection().baseUrl().equals(proposed.connection().baseUrl()))
        .map(saved -> protection.recover(institutionId, saved.protectedSecret()))
        .orElse("");
  }

  /**
   * Stores a verified configuration.
   *
   * @param proposed what the administrator sent, to know whether the secret was written again
   */
  private void keep(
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
    // The names of the fields only: the history keeps the values.
    LOG.info(
        "Keycloak configuration saved: authorId={} changed={}",
        authorId,
        changes.stream().map(HistoryRecord.FieldChange::field).toList());
  }

  private record Checked(KeycloakCredentials credentials, Optional<KeycloakProblem> problem) {}
}

package ec.edu.mentora.idn.application.port.out.account;

import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.LinkOutcome;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import java.util.Optional;
import java.util.UUID;

/** Which Keycloak account each user of an institution signs in with. */
public interface KeycloakLinkStorePort {
  Optional<String> subjectOf(UUID institutionId, UUID userId);

  Optional<UUID> userOf(UUID institutionId, String subject);

  /** The user with that local user name. */
  Optional<UUID> userNamed(UUID institutionId, String username);

  /**
   * Replaces the link of the user and writes the history together, or changes nothing. It never
   * answers that the account does not exist: that is known only by Keycloak.
   */
  LinkOutcome link(UUID institutionId, UUID userId, KeycloakAccount account, HistoryRecord record);

  /** Removes the link of the user and writes the history together. */
  void unlink(UUID institutionId, UUID userId, HistoryRecord record);
}

package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.ExternalIdentity;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.LinkOutcome;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What an administrator does to link a user with an account of Keycloak, and what that link means.
 */
public interface KeycloakLinkUseCase {

  /** Looks up the accounts that match the text, each with the user already linked to it. */
  List<FoundKeycloakAccount> search(UUID institutionId, String text);

  /** Empty when the user is not linked to any account. */
  Optional<UserKeycloakLink> linkOf(UUID institutionId, UUID userId);

  Optional<UUID> userNamed(UUID institutionId, String username);

  /** A different previous link is replaced and the sessions of the user end. */
  LinkOutcome link(UUID institutionId, UUID userId, String subject, UUID authorId);

  /** Removes the link of a user and ends the sessions. Whether the institution has that user. */
  boolean unlink(UUID institutionId, UUID userId, UUID authorId);

  /**
   * The user of the institution, or empty when nobody linked that identity: authenticating with a
   * provider is not enough to get in.
   *
   * @throws ServiceUnavailableException when the identities cannot be read, so nobody gets in
   *     either
   */
  Optional<UUID> resolve(UUID institutionId, ExternalIdentity identity);

  /** An account of Keycloak and, when it has one, the user already linked to it. */
  record FoundKeycloakAccount(KeycloakAccount account, @Nullable UUID linkedUserId) {}

  /**
   * The link of a user.
   *
   * @param account null when the Keycloak in use no longer has that account
   */
  record UserKeycloakLink(String subject, @Nullable KeycloakAccount account) {}
}

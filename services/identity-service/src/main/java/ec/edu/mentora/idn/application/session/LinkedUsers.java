package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.account.KeycloakLinkUseCase;
import ec.edu.mentora.idn.application.port.out.session.UserSessionStorePort;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.ExternalIdentity;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** The users of the institution a provider may vouch for. */
@UseCase
public final class LinkedUsers {
  private final KeycloakLinkUseCase identities;
  private final SessionIssuer sessions;
  private final UserSessionStorePort store;

  public LinkedUsers(
      KeycloakLinkUseCase identities,
      SessionIssuer sessions,
      UserSessionStorePort store) {
    this.identities = identities;
    this.sessions = sessions;
    this.store = store;
  }

  <T> T transaction(UUID institutionId, Supplier<T> operation) {
    return store.inTransaction(institutionId, operation);
  }

  /** The user linked to that subject whose roles may sign in that way. */
  Optional<UUID> admitted(ProviderRef provider, String subject, SessionSource source) {
    return identities
        .resolve(provider.institutionId(), new ExternalIdentity(provider.providerId(), subject))
        .filter(user -> sessions.rolesFor(provider.institutionId(), user, source).isPresent());
  }
}

package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.access.AccessProviderRegistry;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSessionPort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Closes the sessions a user keeps open in the Keycloak of the installation. */
@UseCase
public final class ProviderSessions {
  private final UserIdentityStorePort identities;
  private final AccessProviderRegistry registry;

  public ProviderSessions(UserIdentityStorePort identities, AccessProviderRegistry registry) {
    this.identities = identities;
    this.registry = registry;
  }

  /** A user without an account there has nothing to close. */
  void endAll(UUID institutionId, UUID userId) {
    ProviderRef provider =
        new ProviderRef(
            institutionId, AccessProviders.ownAccountsId(institutionId), ProviderKind.KEYCLOAK);
    identities
        .findSubject(institutionId, userId, provider.providerId())
        .ifPresent(
            subject ->
                registry
                    .find(provider.kind(), ProviderSessionPort.class)
                    .orElseThrow(() -> new IllegalStateException("Keycloak has no session adapter"))
                    .endSessions(provider, subject));
  }
}

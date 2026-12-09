package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.access.AccessProviderRegistry;
import ec.edu.mentora.idn.application.port.out.provider.NewUser;
import ec.edu.mentora.idn.application.port.out.provider.ProvisioningOutcome;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderRef;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;

/** The accounts identity-service creates in the Keycloak of the installation. */
@UseCase
public final class OwnProviderAccounts {
  private final AccessProviderRegistry registry;

  public OwnProviderAccounts(AccessProviderRegistry registry) {
    this.registry = registry;
  }

  /** The identifier of the account, or empty when another one holds the data of this person. */
  Optional<UUID> ensure(UUID institutionId, NewUser user) {
    ProvisioningOutcome outcome = adapter().ensureUser(provider(institutionId), user);
    return outcome instanceof ProvisioningOutcome.Ready ready
        ? Optional.of(UUID.fromString(ready.externalSubject()))
        : Optional.empty();
  }

  /** Whether that account is still the one of the person. */
  boolean holds(UUID institutionId, NewUser user, UUID accountId) {
    return adapter().holds(provider(institutionId), user, accountId.toString());
  }

  private UserProvisioningPort adapter() {
    return registry
        .find(ProviderKind.KEYCLOAK, UserProvisioningPort.class)
        .orElseThrow(() -> new IllegalStateException("Keycloak accounts have no adapter"));
  }

  private static ProviderRef provider(UUID institutionId) {
    return new ProviderRef(
        institutionId, AccessProviders.ownAccountsId(institutionId), ProviderKind.KEYCLOAK);
  }
}

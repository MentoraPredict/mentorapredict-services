package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.port.out.provider.NewUser;
import ec.edu.mentora.idn.application.port.out.provider.ProvisioningOutcome;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderRef;
import org.springframework.stereotype.Component;

/** Creates and disables the users of Keycloak. */
@Component
final class KeycloakAccountProvisioning implements UserProvisioningPort {
  private final KeycloakInstitutionAccounts accounts;

  KeycloakAccountProvisioning(KeycloakSettings settings) {
    this.accounts = new KeycloakInstitutionAccounts(settings);
  }

  @Override
  public ProviderKind kind() {
    return ProviderKind.KEYCLOAK;
  }

  @Override
  public ProvisioningOutcome ensureUser(ProviderRef provider, NewUser user) {
    return accounts
        .ensure(provider.institutionId(), user)
        .<ProvisioningOutcome>map(ProvisioningOutcome.Ready::new)
        .orElseGet(ProvisioningOutcome.Conflict::new);
  }

  @Override
  public boolean holds(ProviderRef provider, NewUser user, String externalSubject) {
    return accounts.holds(provider.institutionId(), user, externalSubject);
  }

  @Override
  public void disableUser(ProviderRef provider, String externalSubject) {
    accounts.disable(externalSubject);
  }
}

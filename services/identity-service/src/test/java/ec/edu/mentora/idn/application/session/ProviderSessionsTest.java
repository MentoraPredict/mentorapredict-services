package ec.edu.mentora.idn.application.session;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.access.AccessProviderRegistry;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSessionPort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProviderSessionsTest {
  private final UserIdentityStorePort identities = mock(UserIdentityStorePort.class);
  private final ProviderSessionPort keycloak = mock(ProviderSessionPort.class);
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final UUID provider = AccessProviders.ownAccountsId(institution);

  @Test
  void closesTheSessionsOfTheLinkedAccount() {
    when(identities.findSubject(institution, user, provider)).thenReturn(Optional.of("sub-1"));

    sessions().endAll(institution, user);

    verify(keycloak)
        .endSessions(new ProviderRef(institution, provider, ProviderKind.KEYCLOAK), "sub-1");
  }

  @Test
  void aUserWithOnlyALocalAccountHasNothingToCloseThere() {
    when(identities.findSubject(institution, user, provider)).thenReturn(Optional.empty());

    sessions().endAll(institution, user);

    verifyNoInteractions(keycloak);
  }

  private ProviderSessions sessions() {
    when(keycloak.kind()).thenReturn(ProviderKind.KEYCLOAK);
    return new ProviderSessions(identities, new AccessProviderRegistry(List.of(keycloak)));
  }
}

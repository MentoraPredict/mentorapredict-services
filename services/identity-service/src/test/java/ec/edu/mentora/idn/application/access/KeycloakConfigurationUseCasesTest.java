package ec.edu.mentora.idn.application.access;

import static ec.edu.mentora.idn.application.access.KeycloakFixtures.keeper;
import static ec.edu.mentora.idn.application.access.KeycloakFixtures.proposal;
import static ec.edu.mentora.idn.application.access.KeycloakFixtures.stored;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.access.KeycloakChangeResult;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConnectionCheckPort;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSecretProtectionPort;
import ec.edu.mentora.idn.domain.access.KeycloakProblem;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KeycloakConfigurationUseCasesTest {
  private final KeycloakConfigurationStorePort store = mock(KeycloakConfigurationStorePort.class);
  private final ProviderSecretProtectionPort protection = mock(ProviderSecretProtectionPort.class);
  private final KeycloakConnectionCheckPort connections = mock(KeycloakConnectionCheckPort.class);
  private final UUID institution = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();

  private final KeycloakProposals proposals = new KeycloakProposals(store, protection, connections);
  private final SaveKeycloakConfiguration save =
      new SaveKeycloakConfiguration(proposals, keeper(store, protection));

  @BeforeEach
  void everythingWorks() {
    when(connections.permits(any())).thenReturn(true);
    when(connections.check(any())).thenReturn(Optional.empty());
    when(protection.protect(institution, "new")).thenReturn("sealed");
    when(protection.recover(institution, "sealed")).thenReturn("stored");
    when(store.find(institution)).thenReturn(Optional.empty());
    when(store.linkedSubjects(institution)).thenReturn(Set.of());
  }

  @Test
  void savesAVerifiedConfigurationWithItsSecretProtected() {
    assertThat(save.execute(institution, proposal("https://one", "new"), false, author))
        .isEqualTo(new KeycloakChangeResult.Accepted());

    verify(store).save(eq(institution), eq(stored("https://one")), any());
  }

  @Test
  void savesNothingWhenACheckFails() {
    when(connections.check(any())).thenReturn(Optional.of(KeycloakProblem.CLIENT_REJECTED));

    assertThat(save.execute(institution, proposal("https://one", "new"), true, author))
        .isEqualTo(new KeycloakChangeResult.Refused(KeycloakProblem.CLIENT_REJECTED));

    verify(store, never()).save(any(), any(), any());
  }

  @Test
  void refusesAnAddressThatIsNotAllowedWithoutCallingIt() {
    when(connections.permits(any())).thenReturn(false);

    assertThat(save.execute(institution, proposal("http://one", "new"), false, author))
        .isEqualTo(new KeycloakChangeResult.Refused(KeycloakProblem.ADDRESS_NOT_ALLOWED));

    verify(connections, never()).check(any());
  }

  @Test
  void sendsTheStoredSecretOnlyToTheAddressItWasSavedFor() {
    saved("https://one");
    var test = new TestKeycloakConfiguration(proposals);

    assertThat(test.execute(institution, proposal("https://one", "")))
        .isEqualTo(new KeycloakChangeResult.Accepted());
    verify(connections).check(proposal("https://one", "stored"));

    assertThat(test.execute(institution, proposal("https://elsewhere", "")))
        .isEqualTo(new KeycloakChangeResult.Refused(KeycloakProblem.SECRET_REQUIRED));
    verify(connections, never()).check(proposal("https://elsewhere", "stored"));
  }

  @Test
  void asksForConfirmationWhenAccountsWouldStopWorking() {
    when(store.linkedSubjects(institution)).thenReturn(Set.of("a", "b", "c"));
    when(connections.absent(proposal("https://one", "new"), Set.of("a", "b", "c"))).thenReturn(2);

    assertThat(save.execute(institution, proposal("https://one", "new"), false, author))
        .isEqualTo(new KeycloakChangeResult.ConfirmationNeeded(2));
    verify(store, never()).save(any(), any(), any());

    assertThat(save.execute(institution, proposal("https://one", "new"), true, author))
        .isEqualTo(new KeycloakChangeResult.Accepted());
  }

  private void saved(String address) {
    when(store.find(institution)).thenReturn(Optional.of(stored(address)));
  }
}

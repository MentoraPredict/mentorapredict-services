package ec.edu.mentora.idn.application.access;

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
import ec.edu.mentora.idn.application.port.out.provider.InstallationKeycloakPort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConnectionCheckPort;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSecretProtectionPort;
import ec.edu.mentora.idn.domain.access.KeycloakProblem;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RestoreKeycloakConfigurationTest {
  private final KeycloakConfigurationStorePort store = mock(KeycloakConfigurationStorePort.class);
  private final KeycloakConnectionCheckPort connections = mock(KeycloakConnectionCheckPort.class);
  private final InstallationKeycloakPort installation = mock(InstallationKeycloakPort.class);
  private final UUID institution = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();

  private final RestoreKeycloakConfiguration restore =
      new RestoreKeycloakConfiguration(
          store,
          connections,
          installation,
          new KeycloakKeeper(store, mock(ProviderSecretProtectionPort.class), installation));

  @BeforeEach
  void somethingWasSaved() {
    when(store.find(institution)).thenReturn(Optional.of(stored("https://one")));
  }

  @Test
  void restoresTheConfigurationOfTheInstallation() {
    when(store.linkedSubjects(institution)).thenReturn(Set.of());
    when(installation.credentials()).thenReturn(proposal("https://original", "original"));

    assertThat(restore.execute(institution, false, author))
        .isEqualTo(new KeycloakChangeResult.Accepted());

    verify(store).discard(eq(institution), any());
  }

  @Test
  void countsEveryAccountWhenTheOriginalKeycloakDoesNotAnswer() {
    when(store.linkedSubjects(institution)).thenReturn(Set.of("a", "b"));
    when(installation.credentials()).thenReturn(proposal("https://original", "original"));
    when(connections.check(proposal("https://original", "original")))
        .thenReturn(Optional.of(KeycloakProblem.UNREACHABLE));

    assertThat(restore.execute(institution, false, author))
        .isEqualTo(new KeycloakChangeResult.ConfirmationNeeded(2));
    verify(store, never()).discard(any(), any());
  }
}

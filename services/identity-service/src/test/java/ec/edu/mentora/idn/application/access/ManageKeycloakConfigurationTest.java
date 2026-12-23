package ec.edu.mentora.idn.application.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.access.KeycloakConfigurationUseCase.ChangeResult;
import ec.edu.mentora.idn.application.port.out.provider.InstallationKeycloakPort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort.StoredKeycloakConfiguration;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConnectionCheckPort;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSecretProtectionPort;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakProblem;
import java.net.URI;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ManageKeycloakConfigurationTest {

  private final KeycloakConfigurationStorePort store = mock(KeycloakConfigurationStorePort.class);
  private final ProviderSecretProtectionPort protection = mock(ProviderSecretProtectionPort.class);
  private final KeycloakConnectionCheckPort connections = mock(KeycloakConnectionCheckPort.class);
  private final InstallationKeycloakPort installation = mock(InstallationKeycloakPort.class);
  private final UUID institution = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();
  private final ManageKeycloakConfiguration configuration =
      new ManageKeycloakConfiguration(store, protection, connections, installation);

  @Test
  void theSavedConnectionIsReadWithoutItsSecret() {
    when(store.find(institution)).thenReturn(Optional.of(stored("https://one")));

    assertThat(configuration.read(institution)).contains(stored("https://one").connection());
  }

  @Test
  void restoringWhenNothingWasSavedChangesNothing() {
    when(store.find(institution)).thenReturn(Optional.empty());

    assertThat(configuration.restore(institution, false, author))
        .isEqualTo(new ChangeResult.Accepted());
    verify(store, never()).discard(any(), any());
  }

  @Nested
  class Saving {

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
      assertThat(configuration.save(institution, proposal("https://one", "new"), false, author))
          .isEqualTo(new ChangeResult.Accepted());

      verify(store).save(eq(institution), eq(stored("https://one")), any());
    }

    @Test
    void savesNothingWhenACheckFails() {
      when(connections.check(any())).thenReturn(Optional.of(KeycloakProblem.CLIENT_REJECTED));

      assertThat(configuration.save(institution, proposal("https://one", "new"), true, author))
          .isEqualTo(new ChangeResult.Refused(KeycloakProblem.CLIENT_REJECTED));

      verify(store, never()).save(any(), any(), any());
    }

    @Test
    void refusesAnAddressThatIsNotAllowedWithoutCallingIt() {
      when(connections.permits(any())).thenReturn(false);

      assertThat(configuration.save(institution, proposal("http://one", "new"), false, author))
          .isEqualTo(new ChangeResult.Refused(KeycloakProblem.ADDRESS_NOT_ALLOWED));

      verify(connections, never()).check(any());
    }

    @Test
    void sendsTheStoredSecretOnlyToTheAddressItWasSavedFor() {
      when(store.find(institution)).thenReturn(Optional.of(stored("https://one")));

      assertThat(configuration.test(institution, proposal("https://one", "")))
          .isEqualTo(new ChangeResult.Accepted());
      verify(connections).check(proposal("https://one", "stored"));

      assertThat(configuration.test(institution, proposal("https://elsewhere", "")))
          .isEqualTo(new ChangeResult.Refused(KeycloakProblem.SECRET_REQUIRED));
      verify(connections, never()).check(proposal("https://elsewhere", "stored"));
    }

    @Test
    void asksForConfirmationWhenAccountsWouldStopWorking() {
      when(store.linkedSubjects(institution)).thenReturn(Set.of("a", "b", "c"));
      when(connections.absent(proposal("https://one", "new"), Set.of("a", "b", "c"))).thenReturn(2);

      assertThat(configuration.save(institution, proposal("https://one", "new"), false, author))
          .isEqualTo(new ChangeResult.ConfirmationNeeded(2));
      verify(store, never()).save(any(), any(), any());

      assertThat(configuration.save(institution, proposal("https://one", "new"), true, author))
          .isEqualTo(new ChangeResult.Accepted());
    }
  }

  @Nested
  class Restoring {

    @BeforeEach
    void somethingWasSaved() {
      when(store.find(institution)).thenReturn(Optional.of(stored("https://one")));
    }

    @Test
    void restoresTheConfigurationOfTheInstallation() {
      when(store.linkedSubjects(institution)).thenReturn(Set.of());
      when(installation.credentials()).thenReturn(proposal("https://original", "original"));

      assertThat(configuration.restore(institution, false, author))
          .isEqualTo(new ChangeResult.Accepted());

      verify(store).discard(eq(institution), any());
    }

    @Test
    void countsEveryAccountWhenTheOriginalKeycloakDoesNotAnswer() {
      when(store.linkedSubjects(institution)).thenReturn(Set.of("a", "b"));
      when(installation.credentials()).thenReturn(proposal("https://original", "original"));
      when(connections.check(proposal("https://original", "original")))
          .thenReturn(Optional.of(KeycloakProblem.UNREACHABLE));

      assertThat(configuration.restore(institution, false, author))
          .isEqualTo(new ChangeResult.ConfirmationNeeded(2));

      verify(store, never()).discard(any(), any());
    }
  }

  private static KeycloakCredentials proposal(String address, String secret) {
    return new KeycloakCredentials(connection(address), secret);
  }

  /** What is stored once the secret of {@code address} is sealed. */
  private static StoredKeycloakConfiguration stored(String address) {
    return new StoredKeycloakConfiguration(connection(address), "sealed");
  }

  private static KeycloakConnection connection(String address) {
    URI url = URI.create(address);
    return new KeycloakConnection(url, url, "school", "identity-service");
  }
}

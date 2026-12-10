package ec.edu.mentora.idn.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort.StoredKeycloakConfiguration;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSecretProtectionPort;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class KeycloakConfigurationResolverTest {
  @Test
  void usesStoredChangesWithoutRestartingAndFallsBackToTheInstallation() {
    var store = mock(KeycloakConfigurationStorePort.class);
    var protection = mock(ProviderSecretProtectionPort.class);
    var defaults = new KeycloakSettings(URI.create("https://old"), "realm", "client", "old");
    var resolver =
        new KeycloakConfigurationResolver(
            store, protection, defaults, new KeycloakPublicAddress(URI.create("https://old")));
    UUID institution = UUID.randomUUID();
    var connection =
        new KeycloakConnection(
            URI.create("https://new"), URI.create("https://public"), "new-realm", "client");
    when(store.find(institution))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(new StoredKeycloakConfiguration(connection, "encrypted")));
    when(protection.recover(institution, "encrypted")).thenReturn("secret");

    assertThat(resolver.of(institution).settings().baseUrl()).hasToString("https://old");
    var updated = resolver.of(institution);
    assertThat(updated.settings().baseUrl()).hasToString("https://new");
    assertThat(updated.address().url()).hasToString("https://public");
    assertThat(updated.settings().clientSecret()).isEqualTo("secret");
  }
}

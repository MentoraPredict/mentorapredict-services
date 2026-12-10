package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakProblem;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

/** Whether the realm exists and names the public address the administrator gave. */
@Component
final class KeycloakRealmProbe {
  Optional<KeycloakProblem> examine(KeycloakCredentials credentials) {
    try {
      Discovery discovery =
          KeycloakRestClients.create(KeycloakSettings.of(credentials))
              .get()
              .uri(
                  "/realms/{realm}/.well-known/openid-configuration",
                  credentials.connection().realm())
              .retrieve()
              .body(Discovery.class);
      if (discovery == null) {
        return Optional.of(KeycloakProblem.UNREACHABLE);
      }
      return credentials.connection().issuer().equals(discovery.issuer())
          ? Optional.empty()
          : Optional.of(KeycloakProblem.PUBLIC_ADDRESS_MISMATCH);
    } catch (HttpClientErrorException.NotFound missing) {
      return Optional.of(KeycloakProblem.REALM_NOT_FOUND);
    } catch (RestClientException failure) {
      return Optional.of(KeycloakProblem.UNREACHABLE);
    }
  }

  private record Discovery(@Nullable String issuer) {}
}

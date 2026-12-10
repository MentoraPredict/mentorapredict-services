package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakProblem;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Whether the secret is accepted and the service account may manage users. */
@Component
final class KeycloakServiceAccountProbe {
  Optional<KeycloakProblem> examine(KeycloakCredentials credentials) {
    KeycloakSettings settings = KeycloakSettings.of(credentials);
    RestClient http = KeycloakRestClients.create(settings);
    String bearer;
    try {
      bearer = new KeycloakServiceToken(http, settings).request();
    } catch (HttpClientErrorException refused) {
      return Optional.of(KeycloakProblem.CLIENT_REJECTED);
    } catch (RestClientException | ServiceUnavailableException failure) {
      return Optional.of(KeycloakProblem.UNREACHABLE);
    }
    return managesUsers(http, settings.realm(), bearer);
  }

  /**
   * Asks to create a user without any data. Keycloak checks the permission first and then refuses
   * the empty user, so nothing is ever created.
   */
  private static Optional<KeycloakProblem> managesUsers(
      RestClient http, String realm, String bearer) {
    try {
      http.post()
          .uri("/admin/realms/{realm}/users", realm)
          .headers(headers -> headers.setBearerAuth(bearer))
          .contentType(MediaType.APPLICATION_JSON)
          .body(Map.of())
          .retrieve()
          .toBodilessEntity();
      return Optional.of(KeycloakProblem.UNREACHABLE);
    } catch (HttpClientErrorException.BadRequest allowed) {
      return Optional.empty();
    } catch (HttpClientErrorException refused) {
      return Optional.of(KeycloakProblem.MISSING_PERMISSIONS);
    } catch (RestClientException failure) {
      return Optional.of(KeycloakProblem.UNREACHABLE);
    }
  }
}

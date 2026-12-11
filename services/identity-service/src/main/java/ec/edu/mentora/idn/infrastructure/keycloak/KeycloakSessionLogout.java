package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSessionPort;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Ends the sessions of a user through the Keycloak Admin REST API. */
@Component
final class KeycloakSessionLogout implements ProviderSessionPort {
  private final KeycloakConnections connections;

  KeycloakSessionLogout(KeycloakConnections connections) {
    this.connections = connections;
  }

  @Override
  public ProviderKind kind() {
    return ProviderKind.KEYCLOAK;
  }

  @Override
  public void endSessions(ProviderRef provider, String externalSubject) {
    KeycloakSettings settings = connections.of(provider.institutionId()).settings();
    RestClient http = KeycloakRestClients.create(settings);
    KeycloakServiceToken token = new KeycloakServiceToken(http, settings);
    try {
      String bearer = token.request();
      var result =
          http.post()
              .uri("/admin/realms/{realm}/users/{userId}/logout", settings.realm(), externalSubject)
              .headers(headers -> headers.setBearerAuth(bearer))
              .retrieve()
              .toBodilessEntity();
      if (result.getStatusCode().value() != 204) {
        throw new ServiceUnavailableException("Keycloak did not confirm the end of the sessions");
      }
    } catch (RestClientException failure) {
      throw new ServiceUnavailableException("Keycloak could not end the sessions", failure);
    }
  }
}

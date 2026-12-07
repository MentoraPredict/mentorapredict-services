package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.session.SessionLogoutPort;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Ends the sessions of a user through the Keycloak Admin REST API. */
@Component
public final class KeycloakSessionLogout implements SessionLogoutPort {
  private final RestClient http;
  private final KeycloakServiceToken token;
  private final String realm;

  public KeycloakSessionLogout(KeycloakSettings settings) {
    this.http = KeycloakRestClients.create(settings);
    this.token = new KeycloakServiceToken(http, settings);
    this.realm = settings.realm();
  }

  @Override
  public void endSessions(UUID userId) {
    try {
      String bearer = token.request();
      var result =
          http.post()
              .uri("/admin/realms/{realm}/users/{userId}/logout", realm, userId)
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

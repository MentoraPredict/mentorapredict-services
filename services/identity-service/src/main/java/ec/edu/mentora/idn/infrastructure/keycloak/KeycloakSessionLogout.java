package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSessionPort;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderRef;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Ends the sessions of a user through the Keycloak Admin REST API. */
@Component
public final class KeycloakSessionLogout implements ProviderSessionPort {
  private final RestClient http;
  private final KeycloakServiceToken token;
  private final String realm;

  public KeycloakSessionLogout(KeycloakSettings settings) {
    this.http = KeycloakRestClients.create(settings);
    this.token = new KeycloakServiceToken(http, settings);
    this.realm = settings.realm();
  }

  @Override
  public ProviderKind kind() {
    return ProviderKind.KEYCLOAK;
  }

  @Override
  public void endSessions(ProviderRef provider, String externalSubject) {
    try {
      String bearer = token.request();
      var result =
          http.post()
              .uri("/admin/realms/{realm}/users/{userId}/logout", realm, externalSubject)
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

package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Reads users through the Keycloak Admin REST API. */
final class KeycloakUserClient {
  private final RestClient http;
  private final KeycloakServiceToken token;
  private final String realm;

  KeycloakUserClient(KeycloakSettings settings) {
    this.http = KeycloakRestClients.create(settings);
    this.token = new KeycloakServiceToken(http, settings);
    this.realm = settings.realm();
  }

  /**
   * The user, or empty when Keycloak says it does not exist.
   *
   * @throws ServiceUnavailableException when Keycloak cannot give an answer
   */
  Optional<KeycloakUser> find(UUID userId) {
    try {
      // A failure to get the token is never read as "the user does not exist".
      String bearer = token.request();
      return read(userId, bearer);
    } catch (RestClientException failure) {
      throw new ServiceUnavailableException("Keycloak could not confirm the account", failure);
    }
  }

  private Optional<KeycloakUser> read(UUID userId, String bearer) {
    KeycloakUser user;
    try {
      user =
          http.get()
              .uri("/admin/realms/{realm}/users/{userId}", realm, userId)
              .headers(headers -> headers.setBearerAuth(bearer))
              .retrieve()
              .body(KeycloakUser.class);
    } catch (HttpClientErrorException.NotFound missing) {
      return Optional.empty();
    }
    if (user == null || !userId.toString().equals(user.id())) {
      throw new ServiceUnavailableException("Keycloak did not return the requested account");
    }
    return Optional.of(user);
  }
}

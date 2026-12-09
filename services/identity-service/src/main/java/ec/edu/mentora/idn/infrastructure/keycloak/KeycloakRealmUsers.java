package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.KeycloakCredentials;
import java.util.HashSet;
import java.util.Set;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Looks for users in a realm by reading its list page by page. */
final class KeycloakRealmUsers {
  private static final int PAGE = 500;

  int absent(KeycloakCredentials credentials, Set<String> subjects) {
    KeycloakSettings settings = KeycloakSettings.of(credentials);
    RestClient http = KeycloakRestClients.create(settings);
    Set<String> missing = new HashSet<>(subjects);
    try {
      String bearer = new KeycloakServiceToken(http, settings).request();
      int read = PAGE;
      for (int first = 0; read == PAGE && !missing.isEmpty(); first += PAGE) {
        KeycloakUser[] page = page(http, settings.realm(), first, bearer);
        for (KeycloakUser user : page) {
          missing.remove(user.id());
        }
        read = page.length;
      }
      return missing.size();
    } catch (RestClientException failure) {
      throw new ServiceUnavailableException("Keycloak could not list its users", failure);
    }
  }

  private static KeycloakUser[] page(RestClient http, String realm, int first, String bearer) {
    KeycloakUser[] page =
        http.get()
            .uri(
                "/admin/realms/{realm}/users?first={first}&max={max}&briefRepresentation=true",
                realm,
                first,
                PAGE)
            .headers(headers -> headers.setBearerAuth(bearer))
            .retrieve()
            .body(KeycloakUser[].class);
    if (page == null) {
      throw new ServiceUnavailableException("Keycloak did not return its users");
    }
    return page;
  }
}

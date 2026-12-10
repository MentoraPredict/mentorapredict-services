package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.port.out.provider.KeycloakConnectionCheckPort;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakProblem;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;
import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.HashSet;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakAccountProvisioning.KeycloakUser;

/** Runs the checks in order and reports the first one that fails. */
@Component
final class KeycloakConnectionCheck implements KeycloakConnectionCheckPort {
  private final KeycloakAddressPolicy addresses;
  private final KeycloakRealmProbe realm;
  private final KeycloakServiceAccountProbe serviceAccount;
  private final KeycloakCallbackProbe callback;

  KeycloakConnectionCheck(
      KeycloakAddressPolicy addresses,
      KeycloakRealmProbe realm,
      KeycloakServiceAccountProbe serviceAccount,
      KeycloakCallbackProbe callback) {
    this.addresses = addresses;
    this.realm = realm;
    this.serviceAccount = serviceAccount;
    this.callback = callback;
  }

  @Override
  public boolean permits(KeycloakConnection connection) {
    return addresses.permits(connection);
  }

  @Override
  public Optional<KeycloakProblem> check(KeycloakCredentials credentials) {
    return realm
        .examine(credentials)
        .or(() -> serviceAccount.examine(credentials))
        .or(() -> callback.examine(credentials));
  }

  @Override
  public int absent(KeycloakCredentials credentials, Set<String> subjects) {
    return new KeycloakRealmUsers().absent(credentials, subjects);
  }

  /** Looks for users in a realm by reading its list page by page. */
  private static final class KeycloakRealmUsers {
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
}

package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Reads accounts through the Keycloak Admin REST API. */
final class KeycloakDirectoryClient {
  private static final String USERS = "/admin/realms/{realm}/users";

  private final RestClient http;
  private final String realm;
  private final String bearer;

  KeycloakDirectoryClient(KeycloakSettings settings) {
    this.http = KeycloakRestClients.create(settings);
    this.realm = settings.realm();
    try {
      this.bearer = new KeycloakServiceToken(http, settings).request();
    } catch (RestClientException failure) {
      throw new ServiceUnavailableException("Keycloak could not be asked for accounts", failure);
    }
  }

  /** The accounts whose {@code field} is exactly that value. */
  List<KeycloakAccount> exact(String field, String value) {
    try {
      Found[] found =
          http.get()
              .uri(USERS + "?{field}={value}&exact=true&max=20", realm, field, value)
              .headers(headers -> headers.setBearerAuth(bearer))
              .retrieve()
              .body(Found[].class);
      if (found == null) {
        throw new ServiceUnavailableException("Keycloak did not return a search result");
      }
      return Arrays.stream(found).map(Found::account).toList();
    } catch (RestClientException failure) {
      throw new ServiceUnavailableException("Keycloak could not search accounts", failure);
    }
  }

  Optional<KeycloakAccount> byId(UUID id) {
    try {
      Found found =
          http.get()
              .uri(USERS + "/{id}", realm, id)
              .headers(headers -> headers.setBearerAuth(bearer))
              .retrieve()
              .body(Found.class);
      return Optional.ofNullable(found).map(Found::account);
    } catch (HttpClientErrorException.NotFound missing) {
      return Optional.empty();
    } catch (RestClientException failure) {
      throw new ServiceUnavailableException("Keycloak could not read the account", failure);
    }
  }

  private record Found(
      String id,
      String username,
      @Nullable String email,
      @Nullable String firstName,
      @Nullable String lastName) {
    KeycloakAccount account() {
      return new KeycloakAccount(id, username, email, firstName, lastName);
    }
  }
}

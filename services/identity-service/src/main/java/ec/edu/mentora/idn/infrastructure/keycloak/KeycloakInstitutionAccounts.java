package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.provider.NewUser;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.web.client.RestClientException;

/** Recovers ambiguous creations using a stable username and verifies account ownership. */
final class KeycloakInstitutionAccounts {
  private final KeycloakServiceToken token;
  private final KeycloakUserClient users;
  private final KeycloakAccountRequests requests;

  KeycloakInstitutionAccounts(KeycloakSettings settings) {
    var http = KeycloakRestClients.create(settings);
    this.token = new KeycloakServiceToken(http, settings);
    this.users = new KeycloakUserClient(settings);
    this.requests = new KeycloakAccountRequests(http, settings.realm());
  }

  /** The identifier of the account, or empty when another one holds the data of this person. */
  Optional<String> ensure(UUID institutionId, NewUser user) {
    String username = username(institutionId, user.personId());
    try {
      String bearer = token.request();
      requests.create(username, institutionId, user.email(), bearer);
      KeycloakUser[] found = requests.search(username, bearer);
      if (found == null) {
        throw new ServiceUnavailableException("Keycloak did not return an account search result");
      }
      if (found.length != 1 || !matches(found[0], institutionId, username, user.email())) {
        return Optional.empty();
      }
      String accountId = found[0].id();
      if (accountId == null) {
        throw new ServiceUnavailableException("Keycloak did not return the account identifier");
      }
      return Optional.of(UUID.fromString(accountId).toString());
    } catch (RestClientException | IllegalArgumentException failure) {
      throw new ServiceUnavailableException("Keycloak could not provision the account");
    }
  }

  boolean holds(UUID institutionId, NewUser user, String accountId) {
    String username = username(institutionId, user.personId());
    return users
        .find(UUID.fromString(accountId))
        .filter(found -> matches(found, institutionId, username, user.email()))
        .isPresent();
  }

  void disable(String accountId) {
    try {
      requests.disable(accountId, token.request());
    } catch (RestClientException failure) {
      throw new ServiceUnavailableException("Keycloak could not disable the account", failure);
    }
  }

  private static String username(UUID institutionId, UUID personId) {
    return "mp-" + institutionId + "-" + personId;
  }

  private static boolean matches(
      KeycloakUser user, UUID institutionId, String username, String email) {
    return username.equals(user.username())
        && email.equalsIgnoreCase(user.email())
        && List.of(institutionId.toString()).equals(user.attribute("tid"));
  }
}

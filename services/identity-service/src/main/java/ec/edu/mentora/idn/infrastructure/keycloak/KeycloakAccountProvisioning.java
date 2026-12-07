package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.port.out.account.AccountProvisioningPort;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Recovers ambiguous creations using a stable username and verifies account ownership. */
@Component
public final class KeycloakAccountProvisioning implements AccountProvisioningPort {
  private static final String USERS = "/admin/realms/{realm}/users";

  private final RestClient http;
  private final KeycloakServiceToken token;
  private final KeycloakUserClient users;
  private final String realm;

  public KeycloakAccountProvisioning(KeycloakSettings settings) {
    this.http = KeycloakRestClients.create(settings);
    this.token = new KeycloakServiceToken(http, settings);
    this.users = new KeycloakUserClient(settings);
    this.realm = settings.realm();
  }

  @Override
  public Optional<UUID> ensureAccount(UUID institutionId, UUID personId, String email) {
    String username = username(institutionId, personId);
    try {
      String bearer = token.request();
      create(username, institutionId, email, bearer);
      KeycloakUser[] found =
          http.get()
              .uri(
                  builder ->
                      builder
                          .path(USERS)
                          .queryParam("username", username)
                          .queryParam("exact", true)
                          .queryParam("briefRepresentation", false)
                          .build(realm))
              .headers(headers -> headers.setBearerAuth(bearer))
              .retrieve()
              .body(KeycloakUser[].class);
      if (found == null) {
        throw new IllegalStateException("Keycloak did not return an account search result");
      }
      if (found.length != 1 || !matches(found[0], institutionId, username, email)) {
        return Optional.empty();
      }
      String accountId = found[0].id();
      if (accountId == null) {
        throw new IllegalStateException("Keycloak did not return the account identifier");
      }
      return Optional.of(UUID.fromString(accountId));
    } catch (RestClientException | IllegalArgumentException failure) {
      throw new IllegalStateException("Keycloak could not provision the account");
    }
  }

  @Override
  public boolean matchesAccount(UUID institutionId, UUID personId, String email, UUID accountId) {
    return users
        .find(accountId)
        .filter(user -> matches(user, institutionId, username(institutionId, personId), email))
        .isPresent();
  }

  private void create(String username, UUID institutionId, String email, String bearer) {
    try {
      var result =
          http.post()
              .uri(USERS, realm)
              .headers(headers -> headers.setBearerAuth(bearer))
              .contentType(MediaType.APPLICATION_JSON)
              .body(
                  Map.of(
                      "username",
                      username,
                      "email",
                      email,
                      "enabled",
                      true,
                      "emailVerified",
                      false,
                      "requiredActions",
                      List.of("VERIFY_EMAIL", "UPDATE_PASSWORD"),
                      "attributes",
                      Map.of("tid", List.of(institutionId.toString()))))
              .retrieve()
              .toBodilessEntity();
      if (result.getStatusCode().value() != 201) {
        throw new IllegalStateException("Keycloak did not confirm account provisioning");
      }
    } catch (HttpClientErrorException.Conflict duplicate) {
      // The exact search distinguishes reuse of this account from another email conflict.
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

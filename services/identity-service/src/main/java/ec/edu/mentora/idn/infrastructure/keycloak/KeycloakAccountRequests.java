package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** The calls to the Admin API that create, find and disable the account of a person. */
final class KeycloakAccountRequests {
  private static final String USERS = "/admin/realms/{realm}/users";

  private final RestClient http;
  private final String realm;

  KeycloakAccountRequests(RestClient http, String realm) {
    this.http = http;
    this.realm = realm;
  }

  KeycloakUser @Nullable [] search(String username, String bearer) {
    return http.get()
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
  }

  void disable(String accountId, String bearer) {
    http.put()
        .uri(USERS + "/{accountId}", realm, accountId)
        .headers(headers -> headers.setBearerAuth(bearer))
        .contentType(MediaType.APPLICATION_JSON)
        .body(Map.of("enabled", false))
        .retrieve()
        .toBodilessEntity();
  }

  /** An account that already exists is not an error. */
  void create(String username, UUID institutionId, String email, String bearer) {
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
        throw new ServiceUnavailableException("Keycloak did not confirm account provisioning");
      }
    } catch (HttpClientErrorException.Conflict duplicate) {
      // The exact search distinguishes reuse of this account from another email conflict.
    }
  }
}

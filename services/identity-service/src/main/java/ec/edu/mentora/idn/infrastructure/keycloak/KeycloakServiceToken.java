package ec.edu.mentora.idn.infrastructure.keycloak;

import com.fasterxml.jackson.annotation.JsonProperty;
import ec.edu.mentora.idn.application.ServiceUnavailableException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/** Obtains the access token of the service account with the client credentials grant. */
final class KeycloakServiceToken {
  private final RestClient http;
  private final KeycloakSettings settings;

  KeycloakServiceToken(RestClient http, KeycloakSettings settings) {
    this.http = http;
    this.settings = settings;
  }

  /** A new token for each call: these calls are rare, so nothing is cached. */
  String request() {
    if (settings.clientSecret().isBlank()) {
      throw new ServiceUnavailableException("Keycloak service account is not configured");
    }
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "client_credentials");
    form.add("client_id", settings.clientId());
    form.add("client_secret", settings.clientSecret());
    TokenResponse response =
        http.post()
            .uri("/realms/{realm}/protocol/openid-connect/token", settings.realm())
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form)
            .retrieve()
            .body(TokenResponse.class);
    String token = response == null ? null : response.accessToken();
    if (token == null || token.isBlank()) {
      throw new ServiceUnavailableException("Keycloak did not return an access token");
    }
    return token;
  }

  private record TokenResponse(@JsonProperty("access_token") @Nullable String accessToken) {}
}

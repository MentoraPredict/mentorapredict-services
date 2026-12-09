package ec.edu.mentora.idn.infrastructure.keycloak;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/** The calls of the client of identity-service to the token and logout endpoints. */
final class KeycloakTokenEndpoint {
  private static final String PATH = "/realms/{realm}/protocol/openid-connect/";

  private final RestClient http;
  private final KeycloakSettings settings;

  KeycloakTokenEndpoint(KeycloakSettings settings) {
    this.http = KeycloakRestClients.create(settings);
    this.settings = settings;
  }

  @Nullable Tokens exchange(Map<String, String> fields) {
    return post("token", fields).body(Tokens.class);
  }

  /** Ends the session that refresh token belongs to. */
  void logout(String refreshToken) {
    post("logout", Map.of("refresh_token", refreshToken)).toBodilessEntity();
  }

  private RestClient.ResponseSpec post(String endpoint, Map<String, String> fields) {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("client_id", settings.clientId());
    form.add("client_secret", settings.clientSecret());
    fields.forEach(form::add);
    return http.post()
        .uri(PATH + endpoint, settings.realm())
        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
        .body(form)
        .retrieve();
  }

  /** What Keycloak returns for a code. Both values are credentials, so they are never printed. */
  record Tokens(
      @JsonProperty("id_token") @Nullable String idToken,
      @JsonProperty("refresh_token") @Nullable String refreshToken) {
    @Override
    public String toString() {
      return "Tokens[redacted]";
    }
  }
}

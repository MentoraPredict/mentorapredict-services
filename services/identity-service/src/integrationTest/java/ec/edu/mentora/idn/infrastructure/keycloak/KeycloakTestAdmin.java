package ec.edu.mentora.idn.infrastructure.keycloak;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** Test support: prepares the throwaway realm with the administrator of the container. */
final class KeycloakTestAdmin {
  /** Password of the fictitious accounts of the throwaway realm. */
  private static final String PASSWORD = "test-only-password";

  private final RestClient http;

  KeycloakTestAdmin(KeycloakContainer keycloak) {
    this.http = RestClient.create(keycloak.url().toString());
  }

  /** The secret that Keycloak generated for a client when it imported the realm. */
  String clientSecret(String clientId) {
    String bearer = token();
    JsonNode clients = get("/admin/realms/mentora/clients?clientId=" + clientId, bearer);
    String id = clients.get(0).get("id").asString();
    return get("/admin/realms/mentora/clients/" + id + "/client-secret", bearer)
        .get("value")
        .asString();
  }

  /** Creates a fictitious account with the given attributes and returns its identifier. */
  UUID createUser(Map<String, List<String>> attributes) {
    String bearer = token();
    var location =
        http.post()
            .uri("/admin/realms/mentora/users")
            .headers(headers -> headers.setBearerAuth(bearer))
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                Map.of(
                    "username",
                    "fictitious-" + UUID.randomUUID(),
                    "enabled",
                    true,
                    "attributes",
                    attributes))
            .retrieve()
            .toBodilessEntity()
            .getHeaders()
            .getLocation();
    String path = Objects.requireNonNull(location).getPath();
    return UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
  }

  /** A client with a service account that was given no permission over the realm. */
  void createServiceClient(String clientId, String secret) {
    String bearer = token();
    http.post()
        .uri("/admin/realms/mentora/clients")
        .headers(headers -> headers.setBearerAuth(bearer))
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            Map.of(
                "clientId",
                clientId,
                "secret",
                secret,
                "publicClient",
                false,
                "serviceAccountsEnabled",
                true))
        .retrieve()
        .toBodilessEntity();
  }

  /** Lets a client of the throwaway realm sign in with username and password. */
  void allowPasswordSignIn(String clientId) {
    String bearer = token();
    String id =
        get("/admin/realms/mentora/clients?clientId=" + clientId, bearer)
            .get(0)
            .get("id")
            .asString();
    http.put()
        .uri("/admin/realms/mentora/clients/{id}", id)
        .headers(headers -> headers.setBearerAuth(bearer))
        .contentType(MediaType.APPLICATION_JSON)
        .body(Map.of("clientId", clientId, "directAccessGrantsEnabled", true))
        .retrieve()
        .toBodilessEntity();
  }

  /** Creates an account that can sign in, with one realm role, and returns its username. */
  String createSignInAccount(Map<String, List<String>> attributes, String role) {
    UUID id = createUser(attributes);
    String bearer = token();
    String user = "/admin/realms/mentora/users/" + id;
    String username = get(user, bearer).get("username").asString();
    put(user + "/reset-password", bearer, Map.of("type", "password", "value", PASSWORD));
    // Without name and email Keycloak asks to complete the profile before signing in.
    put(
        user,
        bearer,
        Map.of(
            "email",
            username + "@example.test",
            "emailVerified",
            true,
            "firstName",
            "Fictitious",
            "lastName",
            "Account",
            "attributes",
            attributes));
    JsonNode representation = get("/admin/realms/mentora/roles/" + role, bearer);
    http.post()
        .uri(user + "/role-mappings/realm")
        .headers(headers -> headers.setBearerAuth(bearer))
        .contentType(MediaType.APPLICATION_JSON)
        .body(List.of(Map.of("id", representation.get("id").asString(), "name", role)))
        .retrieve()
        .toBodilessEntity();
    return username;
  }

  /** Completes the pending actions of an account and gives it a password. */
  void activate(UUID id, Map<String, List<String>> attributes, String email, String password) {
    String bearer = token();
    String user = "/admin/realms/mentora/users/" + id;
    put(user + "/reset-password", bearer, Map.of("type", "password", "value", password));
    put(
        user,
        bearer,
        Map.of(
            "email",
            email,
            "emailVerified",
            true,
            "requiredActions",
            List.of(),
            "firstName",
            "Fictitious",
            "lastName",
            "Account",
            "attributes",
            attributes));
  }

  int openSessions(UUID id) {
    return get("/admin/realms/mentora/users/" + id + "/sessions", token()).size();
  }

  /** The token response of a password sign-in to an account of {@link #createSignInAccount}. */
  JsonNode passwordTokens(String clientId, String username) {
    return signIn("mentora", clientId, username, PASSWORD);
  }

  private void put(String uri, String bearer, Map<String, ?> body) {
    http.put()
        .uri(uri)
        .headers(headers -> headers.setBearerAuth(bearer))
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .retrieve()
        .toBodilessEntity();
  }

  private JsonNode get(String uri, String bearer) {
    return Objects.requireNonNull(
        http.get()
            .uri(uri)
            .headers(headers -> headers.setBearerAuth(bearer))
            .retrieve()
            .body(JsonNode.class));
  }

  private String token() {
    return signIn("master", "admin-cli", KeycloakContainer.ADMIN, KeycloakContainer.ADMIN)
        .get("access_token")
        .asString();
  }

  private JsonNode signIn(String realm, String clientId, String username, String password) {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "password");
    form.add("client_id", clientId);
    form.add("scope", "openid");
    form.add("username", username);
    form.add("password", password);
    JsonNode response =
        http.post()
            .uri("/realms/{realm}/protocol/openid-connect/token", realm)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form)
            .retrieve()
            .body(JsonNode.class);
    return Objects.requireNonNull(response);
  }
}

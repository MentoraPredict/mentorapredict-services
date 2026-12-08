package ec.edu.mentora.idn.infrastructure.keycloak;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/** Test support: the "mentora" realm running in a throwaway Keycloak. */
public final class KeycloakTestRealm {
  private static final String SERVICE_CLIENT = "identity-service";
  private static final String WEB_CLIENT = "mentora-web";

  private final KeycloakContainer keycloak = new KeycloakContainer();
  private final KeycloakTestAdmin admin = new KeycloakTestAdmin(keycloak);

  private KeycloakTestRealm() {}

  /**
   * One Keycloak for all the integration tests, started on first use. Testcontainers removes it
   * when the test process ends.
   */
  public static KeycloakTestRealm shared() {
    return Holder.REALM;
  }

  /** The {@code iss} of the tokens, as seen from the tests. */
  public String issuer() {
    URI url = keycloak.url();
    return url + "/realms/mentora";
  }

  /**
   * Tokens of a new account with one role in an institution, issued with the claim configuration of
   * the web client. Password sign-in is enabled only in this throwaway realm.
   */
  public Tokens signIn(UUID institution, String role) {
    admin.allowPasswordSignIn(WEB_CLIENT);
    String username = admin.createSignInAccount(tenant(institution), role);
    JsonNode response = admin.passwordTokens(WEB_CLIENT, username);
    return new Tokens(response.get("access_token").asString(), response.get("id_token").asString());
  }

  /** The address of this Keycloak, which both browsers and the service reach. */
  public String address() {
    return keycloak.url().toString();
  }

  /** The secret Keycloak generated for the client of identity-service. */
  public String serviceSecret() {
    return admin.clientSecret(SERVICE_CLIENT);
  }

  /**
   * Does for an account identity-service created what its owner would do from the invitation:
   * verify the email and choose a password.
   */
  public void activate(UUID account, UUID institution, String email, String password) {
    admin.activate(account, tenant(institution), email, password);
  }

  /** An account of the realm that identity-service knows nothing about, and its username. */
  public String strangerOf(UUID institution) {
    return admin.createSignInAccount(tenant(institution), "DOC");
  }

  /** How many sessions the account keeps open in Keycloak. */
  public int openSessions(UUID account) {
    return admin.openSessions(account);
  }

  /** Connection of the service account, with the secret generated on import. */
  KeycloakSettings serviceAccount() {
    return settings(admin.clientSecret(SERVICE_CLIENT));
  }

  KeycloakSettings serviceAccountWithWrongSecret() {
    return settings("not-the-secret");
  }

  /** A service client of the realm that cannot manage users, with the given secret. */
  KeycloakSettings clientWithoutPermissions(String secret) {
    String clientId = "no-roles-" + UUID.randomUUID();
    admin.createServiceClient(clientId, secret);
    return new KeycloakSettings(keycloak.url(), "mentora", clientId, secret);
  }

  UUID createAccountOf(UUID institution) {
    return admin.createUser(tenant(institution));
  }

  UUID createAccountWithoutInstitution() {
    return admin.createUser(Map.of());
  }

  private static Map<String, List<String>> tenant(UUID institution) {
    return Map.of("tid", List.of(institution.toString()));
  }

  private KeycloakSettings settings(String secret) {
    return new KeycloakSettings(keycloak.url(), "mentora", SERVICE_CLIENT, secret);
  }

  /** Compact tokens returned by a sign-in. */
  public record Tokens(String accessToken, String idToken) {}

  private static final class Holder {
    private static final KeycloakTestRealm REALM = new KeycloakTestRealm();
  }
}

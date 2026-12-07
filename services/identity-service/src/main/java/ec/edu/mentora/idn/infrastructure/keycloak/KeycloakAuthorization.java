package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.provider.SignInOutcome;
import ec.edu.mentora.idn.application.session.RedirectSignInSettings;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** The two ends of the authorization code flow with the client of identity-service. */
@Component
class KeycloakAuthorization {
  private final KeycloakSettings settings;
  private final KeycloakPublicAddress address;
  private final RedirectSignInSettings redirects;
  private final KeycloakCodeExchange codes;
  private final KeycloakIdTokens idTokens;

  KeycloakAuthorization(
      KeycloakSettings settings,
      KeycloakPublicAddress address,
      RedirectSignInSettings redirects,
      KeycloakIdTokens idTokens) {
    this.settings = settings;
    this.address = address;
    this.redirects = redirects;
    this.codes = new KeycloakCodeExchange(settings);
    this.idTokens = idTokens;
  }

  /** Where the person signs in. */
  URI page(URI callback, String state) {
    String secret = secret();
    Map<String, String> query =
        Map.of(
            "client_id",
            settings.clientId(),
            "response_type",
            "code",
            "scope",
            "openid",
            "redirect_uri",
            callback.toString(),
            "state",
            state,
            "nonce",
            KeycloakSignInSecrets.nonce(secret, state),
            "code_challenge",
            KeycloakSignInSecrets.challenge(KeycloakSignInSecrets.verifier(secret, state)),
            "code_challenge_method",
            "S256");
    return URI.create(
        address.realmAddress(settings.realm())
            + "/protocol/openid-connect/auth?"
            + query.entrySet().stream()
                .map(
                    entry ->
                        entry.getKey()
                            + "="
                            + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&")));
  }

  /** Who Keycloak says came back with that code. */
  SignInOutcome confirm(String code, String state) {
    String secret = secret();
    return codes
        .idToken(
            code,
            redirects.requiredCallback().toString(),
            KeycloakSignInSecrets.verifier(secret, state))
        .map(token -> idTokens.read(token, KeycloakSignInSecrets.nonce(secret, state)))
        .orElseGet(SignInOutcome.Rejected::new);
  }

  private String secret() {
    if (settings.clientSecret().isBlank()) {
      throw new ServiceUnavailableException("Keycloak sign-in is not configured");
    }
    return settings.clientSecret();
  }
}

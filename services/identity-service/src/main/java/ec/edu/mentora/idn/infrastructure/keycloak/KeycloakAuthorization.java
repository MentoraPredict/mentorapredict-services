package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.provider.SignInOutcome;
import ec.edu.mentora.idn.application.session.RedirectSignInSettings;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.Optional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** The two ends of the authorization code flow with the client of identity-service. */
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

  /**
   * Exchanges the code of Keycloak for the ID token and closes the session it opened.
   * identity-service keeps its own sessions, so one left open in Keycloak would only let the next
   * person at the same browser in without a password.
   */
  private static final class KeycloakCodeExchange {
    private final KeycloakTokenEndpoint endpoint;

    KeycloakCodeExchange(KeycloakSettings settings) {
      this.endpoint = new KeycloakTokenEndpoint(settings);
    }

    /** The ID token, or empty when Keycloak does not accept the code. */
    Optional<String> idToken(String code, String callback, String verifier) {
      try {
        var tokens =
            endpoint.exchange(
                Map.of(
                    "grant_type", "authorization_code",
                    "code", code,
                    "redirect_uri", callback,
                    "code_verifier", verifier));
        String idToken = tokens == null ? null : tokens.idToken();
        if (tokens == null || idToken == null) {
          throw new ServiceUnavailableException("Keycloak did not return an ID token");
        }
        String refreshToken = tokens.refreshToken();
        if (refreshToken != null) {
          endpoint.logout(refreshToken);
        }
        return Optional.of(idToken);
      } catch (HttpClientErrorException.BadRequest refused) {
        return Optional.empty();
      } catch (RestClientException failure) {
        throw new ServiceUnavailableException("Keycloak could not complete the sign-in", failure);
      }
    }
  }

  /**
   * The PKCE verifier and the nonce of one sign-in, derived from its random state with the client
   * secret. They cannot be guessed from the state, which travels in the browser, and nothing has to
   * be stored to know them again when the person comes back.
   */
  private static final class KeycloakSignInSecrets {
    private static final String ALGORITHM = "HmacSHA256";

    private KeycloakSignInSecrets() {}

    static String verifier(String clientSecret, String state) {
      return derive(clientSecret, "pkce:" + state);
    }

    static String nonce(String clientSecret, String state) {
      return derive(clientSecret, "nonce:" + state);
    }

    /** The S256 challenge of a verifier. */
    static String challenge(String verifier) {
      try {
        return encode(
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(verifier.getBytes(StandardCharsets.US_ASCII)));
      } catch (GeneralSecurityException impossible) {
        throw new IllegalStateException("SHA-256 is not available", impossible);
      }
    }

    private static String derive(String secret, String input) {
      try {
        Mac mac = Mac.getInstance(ALGORITHM);
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
        return encode(mac.doFinal(input.getBytes(StandardCharsets.UTF_8)));
      } catch (GeneralSecurityException impossible) {
        throw new IllegalStateException("HMAC-SHA256 is not available", impossible);
      }
    }

    private static String encode(byte[] value) {
      return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }
  }
}

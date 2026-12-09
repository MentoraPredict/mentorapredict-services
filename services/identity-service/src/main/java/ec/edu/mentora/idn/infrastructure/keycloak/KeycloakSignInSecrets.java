package ec.edu.mentora.idn.infrastructure.keycloak;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The PKCE verifier and the nonce of one sign-in, derived from its random state with the client
 * secret. They cannot be guessed from the state, which travels in the browser, and nothing has to
 * be stored to know them again when the person comes back.
 */
final class KeycloakSignInSecrets {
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

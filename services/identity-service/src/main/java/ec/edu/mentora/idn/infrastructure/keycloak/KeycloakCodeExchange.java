package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.Map;
import java.util.Optional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

/**
 * Exchanges the code of Keycloak for the ID token and closes the session it opened.
 * identity-service keeps its own sessions, so one left open in Keycloak would only let the next
 * person at the same browser in without a password.
 */
final class KeycloakCodeExchange {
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

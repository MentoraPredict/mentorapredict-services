package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.session.RedirectSignInSettings;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakProblem;
import java.net.URI;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

/**
 * Whether the client lets people sign in and come back to this service. It asks for a sign-in that
 * may not show any page, which a well configured client answers by returning to the callback.
 */
@Component
final class KeycloakCallbackProbe {
  /** Any well formed value: the sign-in is never completed. */
  private static final String CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";

  private final RedirectSignInSettings redirects;

  KeycloakCallbackProbe(RedirectSignInSettings redirects) {
    this.redirects = redirects;
  }

  Optional<KeycloakProblem> examine(KeycloakCredentials credentials) {
    URI callback = redirects.callback();
    if (callback == null) {
      return Optional.empty();
    }
    try {
      URI returned =
          KeycloakRestClients.create(KeycloakSettings.of(credentials))
              .get()
              .uri(
                  "/realms/{realm}/protocol/openid-connect/auth?client_id={client}"
                      + "&response_type=code&scope=openid&prompt=none&redirect_uri={callback}"
                      + "&code_challenge={challenge}&code_challenge_method=S256",
                  credentials.connection().realm(),
                  credentials.connection().clientId(),
                  callback.toString(),
                  CHALLENGE)
              .retrieve()
              .toBodilessEntity()
              .getHeaders()
              .getLocation();
      return returned != null
              && returned.toString().startsWith(callback.toString())
              && returned.toString().contains("error=login_required")
          ? Optional.empty()
          : Optional.of(KeycloakProblem.CALLBACK_NOT_ALLOWED);
    } catch (HttpClientErrorException refused) {
      return Optional.of(KeycloakProblem.CALLBACK_NOT_ALLOWED);
    } catch (RestClientException failure) {
      return Optional.of(KeycloakProblem.UNREACHABLE);
    }
  }
}

package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.SignInOutcome;
import java.util.List;
import java.util.Set;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/** Reads who an ID token of Keycloak speaks of, once it answers the sign-in with that nonce. */
final class KeycloakIdTokens {
  private final JwtDecoder decoder;

  KeycloakIdTokens(JwtDecoder decoder) {
    this.decoder = decoder;
  }

  SignInOutcome read(String idToken, String nonce) {
    try {
      Jwt token = decoder.decode(idToken);
      String subject = token.getSubject();
      if (subject == null || !nonce.equals(token.getClaimAsString("nonce"))) {
        return new SignInOutcome.Rejected();
      }
      List<String> methods = token.getClaimAsStringList("amr");
      return new SignInOutcome.Authenticated(
          subject, methods == null ? Set.of() : Set.copyOf(methods));
    } catch (BadJwtException invalid) {
      return new SignInOutcome.Rejected();
    } catch (JwtException unreachable) {
      throw new ServiceUnavailableException("The keys of Keycloak cannot be read", unreachable);
    }
  }
}

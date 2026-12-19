package ec.edu.mentora.aud.interfaces.security;

import com.nimbusds.jwt.JWTParser;
import java.text.ParseException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/**
 * Chooses who verifies a token by the issuer it claims: identity-service signs the tokens of every
 * method it handles, and Keycloak the ones it issues itself. The claim is only used to choose: the
 * chosen decoder checks the signature with the keys of that issuer and the issuer again.
 */
final class TrustedIssuersDecoder implements JwtDecoder {
  private final String identityIssuer;
  private final JwtDecoder identity;
  private final JwtDecoder keycloak;

  TrustedIssuersDecoder(String identityIssuer, JwtDecoder identity, JwtDecoder keycloak) {
    this.identityIssuer = identityIssuer;
    this.identity = identity;
    this.keycloak = keycloak;
  }

  @Override
  public Jwt decode(String token) throws JwtException {
    return identityIssuer.equals(claimedIssuer(token))
        ? identity.decode(token)
        : keycloak.decode(token);
  }

  private static String claimedIssuer(String token) {
    try {
      String issuer = JWTParser.parse(token).getJWTClaimsSet().getIssuer();
      return issuer == null ? "" : issuer;
    } catch (ParseException unreadable) {
      // The other decoder rejects it with the proper error.
      return "";
    }
  }
}

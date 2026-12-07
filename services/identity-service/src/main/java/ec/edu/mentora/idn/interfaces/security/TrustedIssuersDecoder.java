package ec.edu.mentora.idn.interfaces.security;

import com.nimbusds.jwt.JWTParser;
import java.text.ParseException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * Chooses who verifies a token by the issuer it claims. The claim is only used to choose: the
 * chosen decoder checks the signature with the keys of that issuer and the issuer again.
 */
final class TrustedIssuersDecoder implements JwtDecoder {
  private final String ownIssuer;
  private final JwtDecoder own;
  private final JwtDecoder external;

  TrustedIssuersDecoder(String ownIssuer, JwtDecoder own, JwtDecoder external) {
    this.ownIssuer = ownIssuer;
    this.own = own;
    this.external = external;
  }

  @Override
  public Jwt decode(String token) {
    return ownIssuer.equals(claimedIssuer(token)) ? own.decode(token) : external.decode(token);
  }

  private static String claimedIssuer(String token) {
    try {
      String issuer = JWTParser.parse(token).getJWTClaimsSet().getIssuer();
      return issuer == null ? "" : issuer;
    } catch (ParseException unreadable) {
      // The external decoder rejects it with the proper error.
      return "";
    }
  }
}

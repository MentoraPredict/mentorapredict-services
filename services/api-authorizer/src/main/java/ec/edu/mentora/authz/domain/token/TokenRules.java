package ec.edu.mentora.authz.domain.token;

import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import java.time.Instant;
import java.util.regex.Pattern;

/** The claim checks of the authorizer contract, applied after the signature. */
public final class TokenRules {
  private static final long CLOCK_DIFFERENCE = 60;
  private static final Pattern SESSION = Pattern.compile("[A-Za-z0-9._-]{1,128}");

  private TokenRules() {}

  public static AccessToken accept(SignedClaims signed, Instant now) {
    var claims = new ClaimReader(signed.claims());
    claims.requireAudience(signed.issuer().audience());
    requireValidity(claims, signed.issuer().maxLifetime().toSeconds(), now.getEpochSecond());
    claims.requireTexts("roles");
    claims.requireText("azp");
    claims.requireText("idp");
    return new AccessToken(
        claims.uuid("sub"),
        claims.uuid("tid"),
        claims.text("sid", SESSION),
        claims.text("jti"),
        signed.keyId(),
        claims.seconds("iat"));
  }

  private static void requireValidity(ClaimReader claims, long longest, long now) {
    long issuedAt = claims.seconds("iat");
    long expiresAt = claims.seconds("exp");
    long startsAt = claims.has("nbf") ? Math.max(issuedAt, claims.seconds("nbf")) : issuedAt;
    boolean tooLong = expiresAt <= issuedAt || expiresAt - issuedAt > longest;
    boolean outside = now > expiresAt + CLOCK_DIFFERENCE || startsAt > now + CLOCK_DIFFERENCE;
    if (tooLong || outside) {
      throw new RefusalException(Reason.OUTSIDE_VALIDITY);
    }
  }
}

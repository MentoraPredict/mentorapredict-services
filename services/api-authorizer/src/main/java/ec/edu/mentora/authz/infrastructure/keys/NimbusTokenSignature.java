package ec.edu.mentora.authz.infrastructure.keys;

import ec.edu.mentora.authz.application.port.out.TokenSignaturePort;
import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import ec.edu.mentora.authz.domain.token.SignedClaims;
import ec.edu.mentora.authz.domain.token.TrustedIssuer;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Verifies RS256 signatures. The {@code iss} claim only selects the trusted issuer: the signature
 * must verify with one of its keys.
 */
public final class NimbusTokenSignature implements TokenSignaturePort {
  private final Map<String, TrustedIssuer> issuers = new HashMap<>();
  private final IssuerKeys keys;

  NimbusTokenSignature(List<TrustedIssuer> trusted, IssuerKeys keys) {
    for (TrustedIssuer issuer : trusted) {
      issuers.put(issuer.issuer(), issuer);
    }
    this.keys = keys;
  }

  /** Reads the keys of the issuers through HTTPS. */
  public static NimbusTokenSignature overHttps(List<TrustedIssuer> trusted, Clock clock) {
    return new NimbusTokenSignature(trusted, new IssuerKeys(new HttpKeySetSource(), clock));
  }

  @Override
  public SignedClaims verify(String token) {
    var jwt = ParsedJwt.parse(token);
    var issuer = trusted(jwt.claims().get("iss"));
    String keyId = jwt.keyId();
    var key = keys.find(issuer, keyId);
    if (key.isEmpty()) {
      throw new RefusalException(Reason.UNTRUSTED_TOKEN);
    }
    jwt.requireSignatureOf(key.get());
    return new SignedClaims(issuer, keyId, jwt.claims());
  }

  private TrustedIssuer trusted(@org.jspecify.annotations.Nullable Object claimed) {
    var issuer = claimed instanceof String name ? issuers.get(name) : null;
    if (issuer == null) {
      throw new RefusalException(Reason.UNTRUSTED_TOKEN);
    }
    return issuer;
  }
}

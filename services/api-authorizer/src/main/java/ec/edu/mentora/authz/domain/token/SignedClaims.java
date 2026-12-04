package ec.edu.mentora.authz.domain.token;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** The claims of a token whose signature was verified with a key of the issuer it names. */
public record SignedClaims(TrustedIssuer issuer, String keyId, Map<String, Object> claims) {
  public SignedClaims {
    claims = Collections.unmodifiableMap(new HashMap<>(claims));
  }
}

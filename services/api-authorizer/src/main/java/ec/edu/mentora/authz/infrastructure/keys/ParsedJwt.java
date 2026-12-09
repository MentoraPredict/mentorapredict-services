package ec.edu.mentora.authz.infrastructure.keys;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import java.security.interfaces.RSAPublicKey;
import java.text.ParseException;
import java.util.Collections;
import java.util.Map;

/** A compact signed JWT, not trusted until its signature is checked. */
final class ParsedJwt {
  private final SignedJWT jwt;
  private final Map<String, Object> claims;

  private ParsedJwt(SignedJWT jwt, Map<String, Object> claims) {
    this.jwt = jwt;
    this.claims = claims;
  }

  static ParsedJwt parse(String token) {
    try {
      var jwt = SignedJWT.parse(token);
      var claims = jwt.getPayload().toJSONObject();
      if (claims == null) {
        throw new RefusalException(Reason.MALFORMED_TOKEN);
      }
      return new ParsedJwt(jwt, claims);
    } catch (ParseException unreadable) {
      throw new RefusalException(Reason.MALFORMED_TOKEN, unreadable);
    }
  }

  Map<String, Object> claims() {
    return Collections.unmodifiableMap(claims);
  }

  /** The identifier of the key, only for the one algorithm that is accepted. */
  String keyId() {
    var header = jwt.getHeader();
    String keyId = header.getKeyID();
    if (!JWSAlgorithm.RS256.equals(header.getAlgorithm()) || keyId == null || keyId.isBlank()) {
      throw new RefusalException(Reason.UNTRUSTED_TOKEN);
    }
    return keyId;
  }

  void requireSignatureOf(RSAPublicKey key) {
    try {
      if (!jwt.verify(new RSASSAVerifier(key))) {
        throw new RefusalException(Reason.UNTRUSTED_TOKEN);
      }
    } catch (JOSEException unverifiable) {
      throw new RefusalException(Reason.UNTRUSTED_TOKEN, unverifiable);
    }
  }
}

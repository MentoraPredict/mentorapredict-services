package ec.edu.mentora.authz.infrastructure.keys;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import ec.edu.mentora.authz.domain.token.TrustedIssuer;
import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;

/** An issuer with one signing key, whose key set can be taken down. */
// A fixture that signs real tokens names the whole signing library.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
final class TestIssuer implements KeySetSource {
  static final String NAME = "https://idn.example";
  static final String KEY = "current";

  private final RSAKey signing;
  private int downloads;
  private boolean down;

  TestIssuer() throws JOSEException {
    signing = new RSAKeyGenerator(2048).keyID(KEY).generate();
  }

  int downloads() {
    return downloads;
  }

  void takeDown(boolean unavailable) {
    down = unavailable;
  }

  static TrustedIssuer trusted() {
    return new TrustedIssuer(
        NAME, URI.create(NAME + "/oauth2/jwks"), "mentora-api", Duration.ofMinutes(5));
  }

  NimbusTokenSignature signatures(Clock clock) {
    return new NimbusTokenSignature(List.of(trusted()), new IssuerKeys(this, clock));
  }

  String token(String keyId) throws JOSEException {
    return token(keyId, NAME);
  }

  String token(String keyId, String issuer) throws JOSEException {
    return signed(new RSASSASigner(signing), JWSAlgorithm.RS256, keyId, issuer);
  }

  static String signed(JWSSigner signer, JWSAlgorithm algorithm, String keyId, String issuer)
      throws JOSEException {
    var header = new JWSHeader.Builder(algorithm).keyID(keyId).build();
    var jwt = new SignedJWT(header, new JWTClaimsSet.Builder().issuer(issuer).build());
    jwt.sign(signer);
    return jwt.serialize();
  }

  @Override
  public String download(URI address) throws IOException {
    if (down || !address.equals(trusted().keySet())) {
      throw new IOException("down");
    }
    downloads++;
    return new JWKSet(signing.toPublicJWK()).toString();
  }
}

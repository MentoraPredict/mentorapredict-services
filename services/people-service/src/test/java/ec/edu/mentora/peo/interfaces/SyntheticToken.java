package ec.edu.mentora.peo.interfaces;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;

/** Signs fictional tokens for the PEO decoder test. */
final class SyntheticToken {
  private SyntheticToken() {}

  static String signed(RSAKey key, String kind) throws Exception {
    Instant now = Instant.now();
    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .issuer(
                kind.equals("issuer")
                    ? "https://other.example.test"
                    : "https://issuer.example.test")
            .audience(kind.equals("audience") ? "other" : "mentora-api")
            .subject("synthetic-user")
            .jwtID("synthetic-id")
            .issueTime(Date.from(now.minusSeconds(300)))
            .expirationTime(Date.from(now.plusSeconds(kind.equals("expired") ? -120 : 300)))
            .claim("sid", "synthetic-session")
            .claim("roles", List.of("ADM"))
            .claim("azp", "synthetic-client")
            .claim("idp", "synthetic-provider")
            .claim("tid", "018f0000-0000-7000-8000-000000000001")
            .build();
    SignedJWT token =
        new SignedJWT(
            new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
    token.sign(new RSASSASigner(key));
    return token.serialize();
  }
}

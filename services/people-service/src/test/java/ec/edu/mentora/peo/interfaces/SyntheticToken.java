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
    JWTClaimsSet.Builder claims =
        new JWTClaimsSet.Builder()
            .issuer(
                kind.equals("issuer")
                    ? "https://other.example.test"
                    : "https://issuer.example.test")
            .audience(kind.equals("audience") ? "other" : "mentora-api")
            .jwtID("synthetic-id")
            .issueTime(Date.from(now.minusSeconds(kind.equals("identity") ? 5 : 300)))
            .claim("sid", "synthetic-session")
            .claim("azp", kind.equals("identity") ? "mentora-web" : "synthetic-client");
    identityClaims(claims, kind);
    timeClaims(claims, kind, now);
    SignedJWT token =
        new SignedJWT(
            new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
            claims.build());
    token.sign(new RSASSASigner(key));
    return token.serialize();
  }

  private static void identityClaims(JWTClaimsSet.Builder claims, String kind) {
    if (!kind.equals("missing-sub")) {
      claims.subject(
          kind.equals("identity") ? "018f0000-0000-7000-8000-000000000002" : "synthetic-user");
    }
    if (!kind.equals("missing-roles")) {
      claims.claim("roles", List.of("ADM"));
    }
    if (!kind.equals("missing-idp")) {
      claims.claim("idp", kind.equals("identity") ? "propio" : "synthetic-provider");
    }
    if (!kind.equals("missing-tid")) {
      claims.claim("tid", "018f0000-0000-7000-8000-000000000001");
    }
    if (kind.equals("identity")) {
      claims.claim("amr", List.of("pwd"));
    }
  }

  private static void timeClaims(JWTClaimsSet.Builder claims, String kind, Instant now) {
    if (kind.equals("future-nbf")) {
      claims.notBeforeTime(Date.from(now.plusSeconds(120)));
    }
    if (!kind.equals("missing-exp")) {
      long seconds = kind.equals("expired") ? -120 : kind.equals("identity") ? 295 : 300;
      claims.expirationTime(Date.from(now.plusSeconds(seconds)));
    }
  }
}

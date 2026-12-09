package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.domain.token.AccessGrant;
import ec.edu.mentora.idn.domain.token.SignIn;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

/**
 * Header and claims of an access token, as published in {@code access-token-v1.schema.json}.
 *
 * @param issuer value of {@code iss}
 * @param audience value inside {@code aud}
 * @param keyId identifier of the key that signs
 */
record AccessTokenParameters(String issuer, String audience, String keyId) {

  JwtEncoderParameters of(AccessGrant grant, Instant issuedAt, Instant expiresAt) {
    SignIn signIn = grant.signIn();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .audience(List.of(audience))
            .issuedAt(issuedAt)
            .expiresAt(expiresAt)
            .id(UUID.randomUUID().toString())
            .subject(grant.userId().toString())
            .claim("sid", signIn.sessionId().toString())
            .claim("tid", grant.institutionId().toString())
            .claim("roles", grant.roles().stream().sorted().toList())
            .claim("azp", signIn.client())
            .claim("idp", signIn.identityProvider())
            .claim("amr", signIn.methods())
            .build();
    return JwtEncoderParameters.from(
        JwsHeader.with(SignatureAlgorithm.RS256).keyId(keyId).build(), claims);
  }
}

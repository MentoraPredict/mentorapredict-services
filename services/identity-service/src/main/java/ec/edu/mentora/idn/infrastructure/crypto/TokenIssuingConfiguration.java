package ec.edu.mentora.idn.infrastructure.crypto;

import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.token.AccessTokenIssuerPort;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import ec.edu.mentora.idn.domain.token.AccessGrant;
import ec.edu.mentora.idn.domain.token.AccessGrant.IssuedAccessToken;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import ec.edu.mentora.idn.domain.token.AccessGrant.SignIn;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

/** Wires the issuer of access tokens. */
@Configuration(proxyBeanMethods = false)
class TokenIssuingConfiguration {

  @Bean
  AccessTokenIssuerPort accessTokenIssuer(
      TokenIssuerSettings settings,
      @Value("${mentora.security.access-token.audience:mentora-api}") String audience) {
    if (!settings.enabled()) {
      return grant -> {
        throw new ServiceUnavailableException("Token issuing is not configured");
      };
    }
    SigningKeys keys = SigningKeys.load(settings);
    return new NimbusAccessTokenIssuer(
        new NimbusJwtEncoder(new ImmutableJWKSet<>(keys.signing())),
        new AccessTokenParameters(settings.issuer(), audience, keys.currentKeyId()),
        Clock.systemUTC());
  }

  /** Signs access tokens that last five minutes. */
  private static final class NimbusAccessTokenIssuer implements AccessTokenIssuerPort {
    static final Duration LIFETIME = Duration.ofMinutes(5);

    private final JwtEncoder encoder;
    private final AccessTokenParameters parameters;
    private final Clock clock;

    NimbusAccessTokenIssuer(JwtEncoder encoder, AccessTokenParameters parameters, Clock clock) {
      this.encoder = encoder;
      this.parameters = parameters;
      this.clock = clock;
    }

    @Override
    public IssuedAccessToken issue(AccessGrant grant) {
      // Tokens carry whole seconds.
      Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
      Instant expiresAt = issuedAt.plus(LIFETIME);
      String value = encoder.encode(parameters.of(grant, issuedAt, expiresAt)).getTokenValue();
      return new IssuedAccessToken(value, expiresAt);
    }
  }

  /**
   * Header and claims of an access token, as published in {@code access-token-v1.schema.json}.
   *
   * @param issuer value of {@code iss}
   * @param audience value inside {@code aud}
   * @param keyId identifier of the key that signs
   */
  private record AccessTokenParameters(String issuer, String audience, String keyId) {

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
}

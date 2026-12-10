package ec.edu.mentora.idn.infrastructure.crypto;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.token.AccessTokenIssuerPort;
import ec.edu.mentora.idn.domain.token.AccessGrant;
import ec.edu.mentora.idn.domain.token.AccessGrant.IssuedAccessToken;
import ec.edu.mentora.idn.domain.token.AccessGrant.SignIn;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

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

  /**
   * The key that signs and the keys that are published. Each key is identified by its thumbprint,
   * so the identifier never has to be configured.
   */
  static final class SigningKeys {
    private static final int MIN_BITS = 2048;

    private final RSAKey current;
    private final JWKSet published;

    private SigningKeys(RSAKey current, List<JWK> published) {
      this.current = current;
      this.published = new JWKSet(published);
    }

    static SigningKeys load(TokenIssuerSettings settings) {
      RSAPrivateCrtKey privateKey = PemKeys.privateKey(settings.signingKey());
      RSAKey publicPart = identified(PemKeys.publicPartOf(privateKey));
      RSAKey current = new RSAKey.Builder(publicPart).privateKey(privateKey).build();
      List<JWK> published = new ArrayList<>();
      published.add(publicPart);
      for (String file : settings.publishedKeys()) {
        published.add(identified(PemKeys.publicKey(file)));
      }
      return new SigningKeys(current, published);
    }

    /** The private key that signs new tokens. */
    JWKSet signing() {
      return new JWKSet(current);
    }

    /** Public keys only: the current one first. */
    JWKSet published() {
      return published;
    }

    String currentKeyId() {
      return current.getKeyID();
    }

    private static RSAKey identified(RSAPublicKey key) {
      if (key.getModulus().bitLength() < MIN_BITS) {
        throw new IllegalStateException("Signing keys need at least 2048 bits");
      }
      try {
        return new RSAKey.Builder(key).keyIDFromThumbprint().build();
      } catch (JOSEException failure) {
        throw new IllegalStateException(failure);
      }
    }

    /** Reads RSA keys from PEM files. Errors name the file, never its content. */
    private static final class PemKeys {
      private PemKeys() {}

      static RSAPrivateCrtKey privateKey(String file) {
        try (InputStream content = Files.newInputStream(Path.of(file))) {
          if (RsaKeyConverters.pkcs8().convert(content) instanceof RSAPrivateCrtKey key) {
            return key;
          }
          throw new IllegalStateException("The key does not carry its public part: " + file);
        } catch (IOException | IllegalArgumentException unreadable) {
          throw new IllegalStateException("Cannot read the private key " + file, unreadable);
        }
      }

      static RSAPublicKey publicKey(String file) {
        try (InputStream content = Files.newInputStream(Path.of(file))) {
          RSAPublicKey key = RsaKeyConverters.x509().convert(content);
          if (key == null) {
            throw new IllegalStateException("Cannot read the public key " + file);
          }
          return key;
        } catch (IOException | IllegalArgumentException unreadable) {
          throw new IllegalStateException("Cannot read the public key " + file, unreadable);
        }
      }

      static RSAPublicKey publicPartOf(RSAPrivateCrtKey key) {
        try {
          return (RSAPublicKey)
              KeyFactory.getInstance("RSA")
                  .generatePublic(new RSAPublicKeySpec(key.getModulus(), key.getPublicExponent()));
        } catch (GeneralSecurityException impossible) {
          throw new IllegalStateException(impossible);
        }
      }
    }
  }
}

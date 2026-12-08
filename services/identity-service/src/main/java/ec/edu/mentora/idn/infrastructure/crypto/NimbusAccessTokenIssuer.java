package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.token.AccessTokenIssuerPort;
import ec.edu.mentora.idn.application.port.out.token.IssuedAccessToken;
import ec.edu.mentora.idn.domain.token.AccessGrant;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.security.oauth2.jwt.JwtEncoder;

/** Signs access tokens that last five minutes. */
final class NimbusAccessTokenIssuer implements AccessTokenIssuerPort {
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

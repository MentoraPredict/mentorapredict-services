package ec.edu.mentora.authz.domain.token;

import java.net.URI;
import java.time.Duration;

/**
 * An issuer whose tokens are accepted: the exact {@code iss} value, where its public keys are, the
 * audience its tokens must name and the longest they may live.
 */
public record TrustedIssuer(String issuer, URI keySet, String audience, Duration maxLifetime) {
  private static final Duration LONGEST = Duration.ofMinutes(5);

  public TrustedIssuer {
    if (issuer.isBlank() || audience.isBlank()) {
      throw new IllegalArgumentException("A trusted issuer needs its name and an audience");
    }
    if (!"https".equals(keySet.getScheme())) {
      throw new IllegalArgumentException("The keys of an issuer are only read through HTTPS");
    }
    // Revocations are kept for a time that only covers tokens of this lifetime.
    if (maxLifetime.isNegative() || maxLifetime.isZero() || maxLifetime.compareTo(LONGEST) > 0) {
      throw new IllegalArgumentException("A token lifetime goes from 1 to 300 seconds");
    }
  }
}

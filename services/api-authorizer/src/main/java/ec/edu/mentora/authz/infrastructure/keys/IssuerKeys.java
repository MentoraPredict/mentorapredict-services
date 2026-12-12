package ec.edu.mentora.authz.infrastructure.keys;

import ec.edu.mentora.authz.domain.token.TrustedIssuer;
import java.net.URI;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** The public keys of every trusted issuer. */
final class IssuerKeys {
  private final Map<URI, CachedKeys> byAddress = new ConcurrentHashMap<>();
  private final KeySetSource source;
  private final Clock clock;

  IssuerKeys(KeySetSource source, Clock clock) {
    this.source = source;
    this.clock = clock;
  }

  /**
   * Empty when the issuer does not publish that identifier.
   *
   * @throws ec.edu.mentora.authz.domain.decision.RefusalException when its keys cannot be obtained
   */
  Optional<RSAPublicKey> find(TrustedIssuer issuer, String keyId) {
    return byAddress
        .computeIfAbsent(
            issuer.keySet(), address -> new CachedKeys(address, source, new RefreshWindow(clock)))
        .find(keyId);
  }
}

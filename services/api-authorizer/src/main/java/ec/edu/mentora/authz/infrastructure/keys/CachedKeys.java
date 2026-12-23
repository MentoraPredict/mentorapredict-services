package ec.edu.mentora.authz.infrastructure.keys;

import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import java.io.IOException;
import java.net.URI;
import java.security.interfaces.RSAPublicKey;
import java.util.Optional;

/** The keys of one issuer: kept for ten minutes and downloaded again for an unknown identifier. */
final class CachedKeys {
  private final URI address;
  private final KeySetSource source;
  private final RefreshWindow window;
  private Optional<PublishedKeys> keys = Optional.empty();

  CachedKeys(URI address, KeySetSource source, RefreshWindow window) {
    this.address = address;
    this.source = source;
    this.window = window;
  }

  synchronized Optional<RSAPublicKey> find(String keyId) {
    var known = current().flatMap(set -> set.find(keyId));
    if (known.isPresent()) {
      return known;
    }
    download();
    return current().orElseThrow(() -> new RefusalException(Reason.KEYS_UNAVAILABLE)).find(keyId);
  }

  private Optional<PublishedKeys> current() {
    return window.isFresh() ? keys : Optional.empty();
  }

  private void download() {
    if (!window.tryDownload()) {
      return;
    }
    try {
      keys = Optional.of(PublishedKeys.parse(source.download(address)));
      window.succeeded();
    } catch (IOException unavailable) {
      // The kept keys still serve; without them the request is refused as unavailable.
    }
  }
}

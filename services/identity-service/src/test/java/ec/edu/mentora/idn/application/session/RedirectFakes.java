package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.out.session.RedirectSignInStorePort;
import ec.edu.mentora.idn.application.port.out.session.RefreshTokenPort;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.idn.domain.session.PendingSignIn.SignInGrant;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** In-memory stand-ins of a sign-in with a provider. */
final class RedirectFakes {
  private RedirectFakes() {}

  /** A clock the test moves forward. */
  static final class MovingClock extends Clock {
    private Instant now = Instant.parse("2026-12-07T10:00:00Z");

    void advance(Duration time) {
      now = now.plus(time);
    }

    @Override
    public Instant instant() {
      return now;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }
  }

  static final class Values implements RefreshTokenPort {
    private int made;

    @Override
    public RefreshToken next() {
      String value = "value-" + ++made;
      return new RefreshToken(value, hashOf(value));
    }

    @Override
    public String hashOf(String token) {
      return "hash-of-" + token;
    }
  }

  static final class Store implements RedirectSignInStorePort {
    private final Map<String, PendingSignIn> pending = new HashMap<>();
    private final Map<String, SignInGrant> grants = new HashMap<>();

    @Override
    public <T> T inTransaction(UUID institutionId, Supplier<T> operation) {
      return operation.get();
    }

    @Override
    public void keepPending(UUID institutionId, String stateHash, PendingSignIn waiting) {
      pending.put(stateHash, waiting);
    }

    @Override
    public Optional<PendingSignIn> takePending(UUID institutionId, String stateHash) {
      return Optional.ofNullable(pending.remove(stateHash));
    }

    @Override
    public void keepGrant(UUID institutionId, String codeHash, SignInGrant grant) {
      grants.put(codeHash, grant);
    }

    @Override
    public Optional<SignInGrant> takeGrant(UUID institutionId, String codeHash) {
      return Optional.ofNullable(grants.remove(codeHash));
    }
  }
}

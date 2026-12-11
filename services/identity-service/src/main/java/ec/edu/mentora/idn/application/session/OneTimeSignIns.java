package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.out.session.RedirectSignInStorePort;
import ec.edu.mentora.idn.application.port.out.session.RefreshTokenPort;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.idn.domain.session.PendingSignIn.SignInGrant;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/** The random values of a sign-in with a provider: each works once and for a short time. */
@UseCase
public final class OneTimeSignIns {
  /** How long a person has to sign in on the page of the provider. */
  static final Duration WAIT = Duration.ofMinutes(10);

  /** How long the application has to exchange its code. */
  static final Duration CODE_LIFETIME = Duration.ofMinutes(1);

  private final RedirectSignInStorePort store;
  private final RefreshTokenPort randomValues;
  private final Clock clock;

  public OneTimeSignIns(RedirectSignInStorePort store, RefreshTokenPort randomValues, Clock clock) {
    this.store = store;
    this.randomValues = randomValues;
    this.clock = clock;
  }

  /** A value nobody can guess, with the hash it is kept as. */
  RefreshTokenPort.RefreshToken random() {
    return randomValues.next();
  }

  /** Keeps what was asked until the person comes back with the state. */
  void await(UUID institutionId, String stateHash, Function<Instant, PendingSignIn> pending) {
    PendingSignIn waiting = pending.apply(clock.instant().plus(WAIT));
    store.inTransaction(
        institutionId,
        () -> {
          store.keepPending(institutionId, stateHash, waiting);
          return Boolean.TRUE;
        });
  }

  /** The sign-in that was waiting for that state, which stops waiting. */
  Optional<PendingSignIn> resume(UUID institutionId, String state) {
    String hash = randomValues.hashOf(state);
    return store
        .inTransaction(institutionId, () -> store.takePending(institutionId, hash))
        .filter(pending -> clock.instant().isBefore(pending.expiresAt()));
  }

  /** A new code that stands for the grant built with its expiry. */
  String issue(UUID institutionId, Function<Instant, SignInGrant> grant) {
    var code = randomValues.next();
    store.keepGrant(institutionId, code.hash(), grant.apply(clock.instant().plus(CODE_LIFETIME)));
    return code.value();
  }

  /** What the code stands for. The code stops working. */
  Optional<SignInGrant> redeem(UUID institutionId, String code) {
    return store
        .takeGrant(institutionId, randomValues.hashOf(code))
        .filter(grant -> clock.instant().isBefore(grant.expiresAt()));
  }
}

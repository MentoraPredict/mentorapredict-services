package ec.edu.mentora.idn.application.authorizationstate;

import ec.edu.mentora.idn.application.port.in.authorizationstate.PublishAuthorizationStateUseCase;
import ec.edu.mentora.idn.application.port.out.authorizationstate.AuthorizationStatePort;
import ec.edu.mentora.idn.application.port.out.authorizationstate.RecentRevocationsPort;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

/**
 * Publishes the whole state every time, so a failed write is repeated and a Valkey that lost its
 * data is filled again. If the revocations cannot be read, nothing is written.
 */
public final class PublishAuthorizationState implements PublishAuthorizationStateUseCase {
  /** Covers the 300 seconds a token lives and the difference between clocks. */
  private static final Duration KEPT = Duration.ofMinutes(10);

  private final RecentRevocationsPort revocations;
  private final AuthorizationStatePort state;
  private final Clock clock;

  public PublishAuthorizationState(
      RecentRevocationsPort revocations, AuthorizationStatePort state, Clock clock) {
    this.revocations = revocations;
    this.state = state;
    this.clock = clock;
  }

  @Override
  public void execute(UUID institutionId) {
    var since = clock.instant().minus(KEPT);
    state.publish(
        institutionId,
        revocations.revokedAfter(institutionId, since),
        revocations.sessionsEndedAfter(institutionId, since),
        KEPT);
  }
}

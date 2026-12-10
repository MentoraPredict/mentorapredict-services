package ec.edu.mentora.idn.application.authorizer;

import ec.edu.mentora.idn.application.port.in.authorizer.PublishAuthorizerStateUseCase;
import ec.edu.mentora.idn.application.port.out.authorizer.AuthorizerStatePort;
import ec.edu.mentora.idn.application.port.out.authorizer.RecentRevocationsPort;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

/**
 * Publishes the whole state every time, so a failed write is repeated and a Valkey that lost its
 * data is filled again. If the revocations cannot be read, nothing is written.
 */
public final class PublishAuthorizerState implements PublishAuthorizerStateUseCase {
  /** Covers the 300 seconds a token lives and the difference between clocks. */
  private static final Duration KEPT = Duration.ofMinutes(10);

  private final RecentRevocationsPort revocations;
  private final AuthorizerStatePort state;
  private final Clock clock;

  public PublishAuthorizerState(
      RecentRevocationsPort revocations, AuthorizerStatePort state, Clock clock) {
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

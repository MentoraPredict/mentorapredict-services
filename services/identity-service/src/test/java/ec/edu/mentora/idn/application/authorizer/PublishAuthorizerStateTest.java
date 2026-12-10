package ec.edu.mentora.idn.application.authorizer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.authorizer.AuthorizerStatePort;
import ec.edu.mentora.idn.application.port.out.authorizer.RecentRevocationsPort;
import ec.edu.mentora.idn.domain.session.UserSession.EndedSession;
import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation;
import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation.UserRevocation;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PublishAuthorizerStateTest {
  private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");
  private static final Duration KEPT = Duration.ofMinutes(10);

  private final UUID institution = UUID.randomUUID();
  private final RecentRevocationsPort revocations = mock(RecentRevocationsPort.class);
  private final AuthorizerStatePort state = mock(AuthorizerStatePort.class);
  private final PublishAuthorizerState publication =
      new PublishAuthorizerState(revocations, state, Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void publishesTheRevocationsAndEndedSessionsThatCanStillAffectAToken() {
    var revocation = new UserRevocation(UUID.randomUUID(), new SessionRevocation(NOW));
    var ended = new EndedSession(UUID.randomUUID(), NOW);
    when(revocations.revokedAfter(institution, NOW.minus(KEPT))).thenReturn(List.of(revocation));
    when(revocations.sessionsEndedAfter(institution, NOW.minus(KEPT))).thenReturn(List.of(ended));

    publication.execute(institution);

    verify(state).publish(institution, List.of(revocation), List.of(ended), KEPT);
  }

  @Test
  void writesNothingWhenTheRevocationsCannotBeRead() {
    when(revocations.revokedAfter(institution, NOW.minus(KEPT)))
        .thenThrow(new ServiceUnavailableException("down"));

    assertThatThrownBy(() -> publication.execute(institution))
        .isInstanceOf(ServiceUnavailableException.class);
    verifyNoInteractions(state);
  }

  @Test
  void writesNothingWhenTheEndedSessionsCannotBeRead() {
    when(revocations.sessionsEndedAfter(institution, NOW.minus(KEPT)))
        .thenThrow(new ServiceUnavailableException("down"));

    assertThatThrownBy(() -> publication.execute(institution))
        .isInstanceOf(ServiceUnavailableException.class);
    verifyNoInteractions(state);
  }
}

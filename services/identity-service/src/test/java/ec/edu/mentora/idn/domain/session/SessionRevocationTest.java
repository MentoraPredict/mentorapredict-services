package ec.edu.mentora.idn.domain.session;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class SessionRevocationTest {
  private static final Instant MOMENT = Instant.parse("2026-12-02T10:15:30.500Z");

  private final SessionRevocation revocation = new SessionRevocation(MOMENT);

  @Test
  void coversTokensIssuedUpToTheRevocation() {
    assertThat(revocation.covers(MOMENT.minusSeconds(60))).isTrue();
    assertThat(revocation.covers(Instant.parse("2026-12-02T10:15:30Z"))).isTrue();
    assertThat(revocation.covers(MOMENT)).isTrue();
  }

  @Test
  void doesNotCoverLaterTokens() {
    assertThat(revocation.covers(Instant.parse("2026-12-02T10:15:31Z"))).isFalse();
  }

  @Test
  void coversATokenThatDoesNotSayWhenItWasIssued() {
    assertThat(revocation.covers(null)).isTrue();
  }
}

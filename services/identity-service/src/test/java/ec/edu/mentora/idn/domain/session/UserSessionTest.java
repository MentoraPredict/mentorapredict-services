package ec.edu.mentora.idn.domain.session;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserSessionTest {
  private static final Instant START = Instant.parse("2026-12-04T08:00:00Z");

  @Test
  void aSessionOfTheWebEndsAfterHalfAnHourWithoutUse() {
    UserSession session = open(SessionClient.WEB);

    assertThat(session.renewableAt(START.plus(Duration.ofMinutes(29)))).isTrue();
    assertThat(session.renewableAt(START.plus(Duration.ofMinutes(30)))).isFalse();
  }

  @Test
  void usingItNeverTakesItPastItsLifetime() {
    Instant late = START.plus(Duration.ofHours(10)).minusSeconds(60);

    UserSession renewed = open(SessionClient.WEB).renewedAt(late);

    assertThat(renewed.idleUntil()).isEqualTo(START.plus(Duration.ofHours(10)));
  }

  @Test
  void aSessionOfThePhoneLastsTwoWeeksWithoutUseAndNinetyDaysAtMost() {
    UserSession session = open(SessionClient.MOBILE);

    assertThat(session.idleUntil()).isEqualTo(START.plus(Duration.ofDays(14)));
    assertThat(session.renewedAt(START.plus(Duration.ofDays(85))).idleUntil())
        .isEqualTo(START.plus(Duration.ofDays(90)));
  }

  @Test
  void anEndedSessionIsNotRenewed() {
    UserSession ended =
        new UserSession(
            UUID.randomUUID(),
            UUID.randomUUID(),
            SessionClient.MOBILE,
            SessionSource.OWN_PASSWORD,
            START,
            START.plus(Duration.ofDays(14)),
            START);

    assertThat(ended.renewableAt(START)).isFalse();
  }

  private static UserSession open(SessionClient client) {
    return UserSession.open(UUID.randomUUID(), UUID.randomUUID(), client, START);
  }
}

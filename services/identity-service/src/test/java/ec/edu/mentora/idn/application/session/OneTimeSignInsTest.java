package ec.edu.mentora.idn.application.session;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.session.PendingSignIn.CodeChallenge;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import java.net.URI;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OneTimeSignInsTest {
  private final RedirectFakes.MovingClock clock = new RedirectFakes.MovingClock();
  private final RedirectFakes.Store store = new RedirectFakes.Store();
  private final RedirectFakes.Values values = new RedirectFakes.Values();
  private final OneTimeSignIns signIns = new OneTimeSignIns(store, values, clock);
  private final UUID institution = UUID.randomUUID();

  @Test
  void aStateResumesItsSignInOnce() {
    String state = awaitOne();

    assertThat(signIns.resume(institution, state)).isPresent();
    assertThat(signIns.resume(institution, state)).isEmpty();
  }

  @Test
  void aStateStopsWaitingAfterTenMinutes() {
    String state = awaitOne();
    clock.advance(Duration.ofMinutes(10));

    assertThat(signIns.resume(institution, state)).isEmpty();
  }

  @Test
  void aCodeWorksOnce() {
    String code = issueOne();

    assertThat(signIns.redeem(institution, code)).isPresent();
    assertThat(signIns.redeem(institution, code)).isEmpty();
  }

  @Test
  void aCodeLastsOneMinute() {
    String code = issueOne();
    clock.advance(Duration.ofMinutes(1));

    assertThat(signIns.redeem(institution, code)).isEmpty();
  }

  private String awaitOne() {
    var state = signIns.random();
    signIns.await(institution, state.hash(), OneTimeSignInsTest::pending);
    return state.value();
  }

  private String issueOne() {
    return signIns.issue(
        institution,
        until -> pending(until).grant(UUID.randomUUID(), SessionSource.OWN_PASSWORD, until));
  }

  private static PendingSignIn pending(java.time.Instant until) {
    return new PendingSignIn(
        UUID.randomUUID(),
        SessionClient.WEB,
        URI.create("http://localhost:5173/auth/callback"),
        new CodeChallenge("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"),
        until);
  }
}

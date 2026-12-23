package ec.edu.mentora.idn.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.account.ChangePasswordUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.application.port.in.session.SignInWithPasswordUseCase.PasswordSignInRequest;
import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import ec.edu.mentora.idn.domain.account.SignInRecord.Outcome;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** A sign-in with a local password and the change of that password. */
class PasswordFlowTest {
  private static final String PASSWORD = "Current-pass-1";
  private static final String CHOSEN = "Another-pass-2";

  private final SessionFlowFixture fixture = new SessionFlowFixture();
  private final PasswordSignInAttempt attempt =
      new PasswordSignInAttempt(
          fixture.credentials,
          fixture.passwordCheck(),
          new VerifiedSignIn(
              fixture.chosenPasswords(),
              fixture.issuer,
              new SignInJournal(fixture.credentials, fixture.audit)),
          fixture.audit);

  private SessionResult signIn(String username, String password, @Nullable String chosen) {
    try (var credentials = new PasswordCredentials(username, password.toCharArray())) {
      return attempt.run(
          fixture.institution,
          new PasswordSignInRequest(
              UUID.randomUUID(),
              credentials,
              new PasswordSignInRequest.Origin(SessionClient.WEB, SessionFlowFixture.ADDRESS),
              chosen),
          true);
    }
  }

  private Outcome recorded() {
    return fixture.records.getLast().outcome();
  }

  private String storedHash() {
    return fixture.credentials.byUser.get(fixture.userId).passwordHash();
  }

  @Test
  void theRightPasswordOpensASessionAndIsRecorded() {
    fixture.account(PASSWORD, false);

    SessionResult result = signIn(" MJPerez ", PASSWORD, null);

    assertThat(result.status()).isEqualTo(SessionResult.Status.OPENED);
    assertThat(recorded()).isEqualTo(Outcome.ACCEPTED);
  }

  @Test
  void aWrongPasswordOrAnUnknownUserIsRejectedAlike() {
    fixture.account(PASSWORD, false);

    assertThat(signIn("mjperez", "wrong-password", null).status())
        .isEqualTo(SessionResult.Status.REJECTED);
    assertThat(signIn("nobody", PASSWORD, null).status()).isEqualTo(SessionResult.Status.REJECTED);
    assertThat(fixture.records).extracting(entry -> entry.outcome()).containsOnly(Outcome.REFUSED);
    assertThat(fixture.grants).isEmpty();
  }

  @Test
  void anAccountIsLockedAfterTooManyWrongPasswords() {
    fixture.account(PASSWORD, false);
    for (int attempts = 0; attempts < 10; attempts++) {
      signIn("mjperez", "wrong-password", null);
    }

    assertThat(signIn("mjperez", PASSWORD, null).status()).isEqualTo(SessionResult.Status.REJECTED);
    assertThat(recorded()).isEqualTo(Outcome.LOCKED);
  }

  @Test
  void aRoleThatNeedsASecondFactorGetsNoSession() {
    fixture.account(PASSWORD, false);
    when(fixture.roles.find(fixture.institution, fixture.userId))
        .thenReturn(Optional.of(Set.of("ADM")));

    assertThat(signIn("mjperez", PASSWORD, null).status()).isEqualTo(SessionResult.Status.REJECTED);
    assertThat(recorded()).isEqualTo(Outcome.SECOND_FACTOR_REQUIRED);
  }

  @Test
  void aTemporaryPasswordMustBeReplacedBeforeTheSessionOpens() {
    fixture.account(PASSWORD, true);

    assertThat(signIn("mjperez", PASSWORD, null).status())
        .isEqualTo(SessionResult.Status.PASSWORD_CHANGE_REQUIRED);
    assertThat(signIn("mjperez", PASSWORD, "short").status())
        .isEqualTo(SessionResult.Status.PASSWORD_NOT_ACCEPTABLE);
    assertThat(signIn("mjperez", PASSWORD, CHOSEN).status()).isEqualTo(SessionResult.Status.OPENED);
    assertThat(storedHash()).isEqualTo("hashed:" + CHOSEN);
    assertThat(fixture.credentials.byUser.get(fixture.userId).account().temporaryPassword())
        .isFalse();
  }

  private ChangePasswordUseCase.Status change(String current, String chosen, UUID session) {
    ChangePassword useCase =
        new ChangePassword(
            fixture.credentials,
            new PasswordChangeAttempt(
                fixture.passwordCheck(),
                fixture.chosenPasswords(),
                new PasswordReplacement(fixture.credentials, fixture.ending, fixture.audit)));
    return useCase.execute(
        fixture.institution,
        new ChangePasswordUseCase.PasswordChange(fixture.userId, session, current, chosen));
  }

  @Test
  void changingThePasswordEndsTheOtherSessionsAndKeepsThisOne() {
    fixture.account(PASSWORD, false);
    UUID session = UUID.randomUUID();

    assertThat(change(PASSWORD, CHOSEN, session)).isEqualTo(ChangePasswordUseCase.Status.CHANGED);

    assertThat(storedHash()).isEqualTo("hashed:" + CHOSEN);
    assertThat(fixture.sessions.endedAll).isEqualTo(1);
    assertThat(fixture.sessions.keptWhenEndingAll).isEqualTo(session);
    assertThat(recorded()).isEqualTo(Outcome.ACCEPTED);
  }

  @Test
  void aWrongCurrentPasswordOrAWeakOneChangesNothing() {
    fixture.account(PASSWORD, false);
    when(fixture.blocklist.contains(any())).thenReturn(false, true);

    assertThat(change("wrong-password", CHOSEN, UUID.randomUUID()))
        .isEqualTo(ChangePasswordUseCase.Status.REJECTED);
    assertThat(recorded()).isEqualTo(Outcome.REFUSED);
    assertThat(change(PASSWORD, PASSWORD, UUID.randomUUID()))
        .isEqualTo(ChangePasswordUseCase.Status.PASSWORD_NOT_ACCEPTABLE);
    assertThat(change(PASSWORD, CHOSEN, UUID.randomUUID()))
        .isEqualTo(ChangePasswordUseCase.Status.CHANGED);
    assertThat(change(CHOSEN, "Compromised-3", UUID.randomUUID()))
        .isEqualTo(ChangePasswordUseCase.Status.PASSWORD_NOT_ACCEPTABLE);
    assertThat(storedHash()).isEqualTo("hashed:" + CHOSEN);
  }
}

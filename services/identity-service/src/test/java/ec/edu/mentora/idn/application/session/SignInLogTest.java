package ec.edu.mentora.idn.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.account.PasswordCheck;
import ec.edu.mentora.idn.application.port.in.session.SignInWithPasswordUseCase.PasswordSignInRequest;
import ec.edu.mentora.idn.application.port.out.account.LocalCredentialStorePort;
import ec.edu.mentora.idn.application.port.out.account.SignInRecordPort;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import ec.edu.mentora.idn.domain.account.SignInRecord.Outcome;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.FailedAttempts;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** A sign-in is written with identifiers and reasons, never with what identifies the person. */
@ExtendWith(OutputCaptureExtension.class)
class SignInLogTest {
  private static final String USERNAME = "mjperez";
  private static final String PASSWORD = "horse-battery-staple";
  private static final String ADDRESS = "203.0.113.7";

  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final LocalCredential credential =
      new LocalCredential(
          new LocalAccount(user, USERNAME, false), "stored-hash", FailedAttempts.none());
  private final SignInAudit audit = new SignInAudit(mock(SignInRecordPort.class));

  @Test
  void aRefusedSignInNamesTheAccountOnlyByItsIdentifier(CapturedOutput output) {
    LocalCredentialStorePort store = mock(LocalCredentialStorePort.class);
    when(store.findByUsername(institution, USERNAME)).thenReturn(Optional.of(credential));
    PasswordCheck check = mock(PasswordCheck.class);
    when(check.judge(any(), any(), any())).thenReturn(PasswordCheck.Verdict.WRONG);
    var attempt = new PasswordSignInAttempt(store, check, mock(VerifiedSignIn.class), audit);

    try (var credentials = new PasswordCredentials(USERNAME, PASSWORD.toCharArray())) {
      attempt.run(
          institution,
          new PasswordSignInRequest(
              UUID.randomUUID(),
              credentials,
              new PasswordSignInRequest.Origin(SessionClient.MOBILE, ADDRESS),
              null),
          true);
    }

    assertThat(output)
        .contains("Sign-in refused", "reason=BAD_CREDENTIALS", "userId=" + user)
        .doesNotContain(USERNAME, PASSWORD, ADDRESS, "stored-hash");
  }

  @Test
  void anAcceptedSignInNamesTheAccountOnlyByItsIdentifier(CapturedOutput output) {
    audit.signIn(institution, credential, Outcome.ACCEPTED, ADDRESS);

    assertThat(output)
        .contains("Sign-in accepted", "userId=" + user)
        .doesNotContain(USERNAME, ADDRESS, "stored-hash");
  }
}

package ec.edu.mentora.idn.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.access.AccessProviderRegistry;
import ec.edu.mentora.idn.application.access.SignInMethods;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase;
import ec.edu.mentora.idn.application.port.in.session.SignInWithPasswordUseCase.PasswordSignInRequest;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.application.port.out.account.LocalCredentialStorePort;
import ec.edu.mentora.idn.application.port.out.account.SignInRecordPort;
import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ec.edu.mentora.idn.application.session.SignInGate.SignInLimits;

/** What stops a sign-in before any account is looked at. */
class SignInWithPasswordTest {
  private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
  private static final String ADDRESS = "203.0.113.7";

  private final UUID institution = UUID.randomUUID();
  private final LocalCredentialStorePort store = mock(LocalCredentialStorePort.class);
  private final SignInRecordPort records = mock(SignInRecordPort.class);
  private final PasswordSignInAttempt attempt = mock(PasswordSignInAttempt.class);
  private final SignInWithPassword signIn =
      new SignInWithPassword(
          store,
          new SignInGate(
              new SignInMethods(
                  mock(AccessProviderUseCase.class), new AccessProviderRegistry(List.of())),
              records,
              new SignInLimits(3),
              Clock.fixed(NOW, ZoneOffset.UTC)),
          attempt);

  @Test
  void anAddressWithTooManyRefusedAttemptsIsNotHeard() {
    when(records.refusalsFrom(institution, ADDRESS, NOW.minus(SignInGate.WINDOW))).thenReturn(3);

    assertThat(execute().status()).isEqualTo(SessionResult.Status.TOO_MANY_ATTEMPTS);
    verifyNoInteractions(store, attempt);
  }

  @Test
  void withoutTheRecordsNobodySignsIn() {
    when(records.refusalsFrom(eq(institution), eq(ADDRESS), any()))
        .thenThrow(new ServiceUnavailableException("down"));

    assertThatThrownBy(() -> execute()).isInstanceOf(ServiceUnavailableException.class);
    verifyNoInteractions(store, attempt);
  }

  private SessionResult execute() {
    try (var credentials = new PasswordCredentials("mjperez", "a password".toCharArray())) {
      return signIn.execute(
          institution,
          new PasswordSignInRequest(
              UUID.randomUUID(),
              credentials,
              new PasswordSignInRequest.Origin(SessionClient.MOBILE, ADDRESS),
              null));
    }
  }
}

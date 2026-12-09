package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.account.ChangePasswordUseCase;
import ec.edu.mentora.idn.application.port.in.session.CloseSessionUseCase;
import ec.edu.mentora.idn.application.port.in.session.RenewSessionUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionResult;
import ec.edu.mentora.idn.application.port.in.session.SignInWithPasswordUseCase;
import ec.edu.mentora.idn.domain.session.SessionClient;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Contract of the routes of the sessions and of the change of password. */
@ConfiguredApiTest
@TestPropertySource(properties = "mentora.sign-in.forwarded-hops=1")
class SessionRoutesTest {
  private static final String SIGN_IN =
      "{\"methodId\":\"0f9b6c1e-2a4d-4f7b-9c3e-5d8a1b2c3d4e\",\"username\":\"mjperez\","
          + "\"password\":\"a long enough password\",\"client\":\"MOBILE\"}";
  private static final String TOKEN = "{\"refreshToken\":\"opaque\"}";
  private static final String CHANGE =
      "{\"currentPassword\":\"the current one\",\"newPassword\":\"the next password\"}";

  @Autowired private TestApi api;
  @MockitoBean private SignInWithPasswordUseCase signIn;
  @MockitoBean private RenewSessionUseCase renewal;
  @MockitoBean private CloseSessionUseCase closure;
  @MockitoBean private ChangePasswordUseCase passwords;

  @Test
  void everyOutcomeOfASignInHasItsStatus() {
    assertThat(signInAnswering(SessionResult.Status.REJECTED)).isEqualTo(401);
    assertThat(signInAnswering(SessionResult.Status.PASSWORD_CHANGE_REQUIRED)).isEqualTo(403);
    assertThat(signInAnswering(SessionResult.Status.PASSWORD_NOT_ACCEPTABLE)).isEqualTo(422);
    assertThat(signInAnswering(SessionResult.Status.TOO_MANY_ATTEMPTS)).isEqualTo(429);
    when(signIn.execute(any(), any())).thenThrow(new ServiceUnavailableException("down"));
    assertThat(post("/v1/sessions", SIGN_IN)).isEqualTo(503);
  }

  @Test
  void theAddressIsTheOneTheTrustedProxyAdded() {
    when(signIn.execute(any(), any())).thenReturn(SessionResult.rejected());

    api.post("/v1/sessions", "", Map.of("X-Forwarded-For", "198.51.100.9, 203.0.113.7"), SIGN_IN);

    verify(signIn)
        .execute(
            eq(TestInstallation.INSTITUTION),
            argThat(request -> request.origin().address().equals("203.0.113.7")));
  }

  @Test
  void theWebCannotSignInWithoutItsOwnHeader() {
    assertThat(post("/v1/sessions", SIGN_IN.replace("MOBILE", "WEB"))).isEqualTo(400);
    verifyNoInteractions(signIn);
  }

  @Test
  void renewingAndClosingNeedNoAccessToken() {
    when(renewal.execute(TestInstallation.INSTITUTION, "opaque", SessionClient.MOBILE))
        .thenReturn(SessionResult.rejected());
    doNothing()
        .doThrow(new ServiceUnavailableException("down"))
        .when(closure)
        .execute(TestInstallation.INSTITUTION, "opaque");

    assertThat(post("/v1/sessions/renewal", TOKEN)).isEqualTo(401);
    assertThat(post("/v1/sessions/closure", TOKEN)).isEqualTo(204);
    assertThat(post("/v1/sessions/closure", TOKEN)).isEqualTo(503);
  }

  @Test
  void aRenewalWithoutATokenIsRefused() {
    assertThat(post("/v1/sessions/renewal", "{}")).isEqualTo(401);
    verifyNoInteractions(renewal);
  }

  @Test
  void anySignedInUserChangesTheirOwnPassword() {
    UUID user = UUID.randomUUID();
    UUID session = UUID.randomUUID();
    var claims = TestAuthority.claims(TestInstallation.INSTITUTION);
    claims.put("sub", user.toString());
    claims.put("sid", session.toString());
    claims.remove("roles");
    when(passwords.execute(any(), any())).thenReturn(ChangePasswordUseCase.Status.CHANGED);

    assertThat(change(TestAuthority.token(claims))).isEqualTo(204);
    verify(passwords)
        .execute(
            eq(TestInstallation.INSTITUTION),
            argThat(
                request -> request.userId().equals(user) && session.equals(request.sessionId())));
  }

  @Test
  void aPasswordIsNotChangedWithoutASessionOfThisInstitution() {
    String foreign = TestAuthority.token(TestAuthority.claims(UUID.randomUUID()));

    assertThat(change("")).isEqualTo(401);
    assertThat(change(foreign)).isEqualTo(403);
    verifyNoInteractions(passwords);
  }

  private int signInAnswering(SessionResult.Status status) {
    when(signIn.execute(any(), any())).thenReturn(SessionResult.of(status));
    return post("/v1/sessions", SIGN_IN);
  }

  private int post(String route, String body) {
    return api.post(route, "", Map.of(), body).status();
  }

  private int change(String token) {
    return api.post("/v1/password-changes", token, Map.of(), CHANGE).status();
  }
}

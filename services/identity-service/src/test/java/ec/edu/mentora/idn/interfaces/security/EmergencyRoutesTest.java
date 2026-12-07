package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.emergency.BeginEmergencyActivationUseCase;
import ec.edu.mentora.idn.application.port.in.emergency.ConfirmEmergencyActivationUseCase;
import ec.edu.mentora.idn.application.port.in.emergency.EmergencyActivationResult;
import ec.edu.mentora.idn.application.port.in.emergency.EmergencySignInResult;
import ec.edu.mentora.idn.application.port.in.emergency.SignInEmergencyAdministratorUseCase;
import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorEnrollment;
import ec.edu.mentora.idn.application.port.out.token.IssuedAccessToken;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Contract of the public emergency routes. */
@ConfiguredApiTest
class EmergencyRoutesTest {
  private static final String BASE = "/v1";
  private static final String CREDENTIALS =
      "{\"username\":\"rector\",\"password\":\"a long enough password\",\"code\":\"123456\"}";
  private static final String ACTIVATION =
      "{\"username\":\"rector\",\"password\":\"a long enough password\",\"activationSecret\":\"s\"}";

  @Autowired private TestApi api;
  @MockitoBean private BeginEmergencyActivationUseCase begin;
  @MockitoBean private ConfirmEmergencyActivationUseCase confirm;
  @MockitoBean private SignInEmergencyAdministratorUseCase signIn;

  @Test
  void signsInWithoutAskingForAToken() {
    when(signIn.execute(any(), any(), any()))
        .thenReturn(
            EmergencySignInResult.signedIn(new IssuedAccessToken("signed", Instant.EPOCH)),
            EmergencySignInResult.of(EmergencySignInResult.Status.REJECTED))
        .thenThrow(new ServiceUnavailableException("down"));

    assertThat(post("/emergency-sessions", CREDENTIALS).body())
        .contains("\"accessToken\":\"signed\"", "\"tokenType\":\"Bearer\"");
    assertThat(post("/emergency-sessions", CREDENTIALS).status()).isEqualTo(401);
    assertThat(post("/emergency-sessions", CREDENTIALS).status()).isEqualTo(503);
    verify(signIn, times(3)).execute(eq(TestInstallation.INSTITUTION), any(), any());
  }

  @Test
  void startsAndConfirmsAnActivation() {
    when(begin.execute(any(), any(), any()))
        .thenReturn(
            EmergencyActivationResult.enrolled(
                new SecondFactorEnrollment("sealed", "BASE32", "otpauth://totp/x")),
            EmergencyActivationResult.of(EmergencyActivationResult.Status.INVALID));
    when(confirm.execute(any(), any(), any()))
        .thenReturn(ConfirmEmergencyActivationUseCase.Status.ACTIVATED);

    TestApi.Reply enrolled = post("/emergency-activations", ACTIVATION);

    assertThat(enrolled.status()).isEqualTo(201);
    assertThat(enrolled.body()).contains("BASE32").doesNotContain("sealed");
    assertThat(post("/emergency-activations", ACTIVATION).status()).isEqualTo(422);
    assertThat(post("/emergency-activations/confirmation", CREDENTIALS).status()).isEqualTo(204);
    verify(begin, times(2)).execute(eq(TestInstallation.INSTITUTION), any(), any());
    verify(confirm).execute(eq(TestInstallation.INSTITUTION), any(), any());
  }

  @Test
  void anIncompleteRequestIsRejected() {
    assertThat(post("/emergency-sessions", "{\"username\":\"rector\"}").status()).isEqualTo(400);
  }

  private TestApi.Reply post(String route, String body) {
    return api.post(BASE + route, "", Map.of(), body);
  }
}

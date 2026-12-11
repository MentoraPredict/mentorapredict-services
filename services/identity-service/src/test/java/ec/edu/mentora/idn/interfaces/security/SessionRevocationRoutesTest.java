package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase.RevokeUserSessionsResult.Status;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Contract and role checks of the session revocation route. */
@ConfiguredApiTest
class SessionRevocationRoutesTest {
  @Autowired private TestApi api;
  @MockitoBean private SessionRevocationUseCase revoke;

  private final UUID institution = TestInstallation.INSTITUTION;
  private final UUID user = UUID.randomUUID();
  private final Map<String, Object> claims = TestAuthority.claims(institution);

  @Test
  void revokesTheUserInTheInstitutionOfTheToken() {
    when(revoke.revoke(any(), any()))
        .thenReturn(RevokeUserSessionsResult.revoked(Instant.parse("2026-12-02T10:15:30Z")));

    TestApi.Reply reply = post(TestAuthority.token(claims));

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body())
        .contains("\"userId\":\"" + user + "\"")
        .contains("\"revokedAt\":\"2026-12-02T10:15:30Z\"");
    verify(revoke).revoke(institution, user);
  }

  @Test
  void mapsTheOtherOutcomesToTheDocumentedStatus() {
    when(revoke.revoke(any(), any()))
        .thenReturn(RevokeUserSessionsResult.of(Status.USER_NOT_FOUND))
        .thenThrow(new ServiceUnavailableException("down"));
    String token = TestAuthority.token(claims);

    assertThat(post(token).status()).isEqualTo(404);
    assertThat(post(token).status()).isEqualTo(503);
  }

  @Test
  void anIdentifierThatIsNotAUuidIsRejected() {
    TestApi.Reply reply =
        api.call("POST", "/v1/users/someone/session-revocations", TestAuthority.token(claims));

    assertThat(reply.status()).isEqualTo(400);
    verifyNothingRevoked();
  }

  @ParameterizedTest
  @ValueSource(strings = {"AUT", "SEC", "DOC", "EST", "REP", "PLT_ADMIN", "PLT_SUPPORT", "adm"})
  void otherRolesCannotRevoke(String role) {
    claims.put("roles", List.of(role));

    assertThat(post(TestAuthority.token(claims)).status()).isEqualTo(403);
    verifyNothingRevoked();
  }

  @Test
  void anAdministratorWithoutAnInstitutionIsForbidden() {
    claims.remove("tid");

    assertThat(post(TestAuthority.token(claims)).status()).isEqualTo(403);
    verifyNothingRevoked();
  }

  @Test
  void theRouteAsksForCredentials() {
    assertThat(post("").status()).isEqualTo(401);
    verifyNothingRevoked();
  }

  @ParameterizedTest
  @ValueSource(strings = {"GET", "PUT", "DELETE"})
  void otherMethodsAreDenied(String method) {
    assertThat(api.call(method, path(), TestAuthority.token(claims)).status()).isEqualTo(403);
    verifyNothingRevoked();
  }

  private TestApi.Reply post(String token) {
    return api.call("POST", path(), token);
  }

  /** The filter asks the same port whether the token is revoked, so only revoking is checked. */
  private void verifyNothingRevoked() {
    verify(revoke, never()).revoke(any(), any());
  }

  private String path() {
    return "/v1/users/" + user + "/session-revocations";
  }
}

package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.EffectivePermissionsUseCase;
import ec.edu.mentora.idn.application.port.out.session.SessionRevocationStorePort;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Grant;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import ec.edu.mentora.idn.domain.role.EffectivePermissions;
import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

/** Contract of the effective permissions of whoever asks. */
@ConfiguredApiTest
class MyPermissionsRoutesTest {
  private static final String ROUTE = "/v1/me/permissions";

  @Autowired private TestApi api;
  @MockitoBean private EffectivePermissionsUseCase permissions;
  @MockitoBean private SessionRevocationStorePort revocations;

  private final UUID institution = TestInstallation.INSTITUTION;
  private final UUID user = UUID.randomUUID();
  private final Map<String, Object> claims = TestAuthority.claims(institution);

  @BeforeEach
  void signIn() {
    claims.put("sub", user.toString());
    claims.put("roles", List.of("DOC"));
    when(permissions.readForAccount(any(), any()))
        .thenReturn(
            new EffectivePermissions(
                "7f3c0a",
                List.of(new Grant("grd.grade.read", Set.of(Scope.TUTORED, Scope.CLASSES))),
                List.of(new Grant("grd.grade.update", Set.of(Scope.CLASSES)))));
  }

  @Test
  void answersAboutTheUserOfTheTokenAsTheContractSays() {
    TestApi.Reply reply = api.call("GET", ROUTE, TestAuthority.token(claims));

    assertThat(reply.status()).isEqualTo(200);
    JsonMapper json = JsonMapper.builder().build();
    assertThat(json.readTree(reply.body()))
        .isEqualTo(
            json.readTree(
                """
                {"version": "7f3c0a",
                 "grants": [{"permission": "grd.grade.read", "scopes": ["c", "t"]}],
                 "denials": [{"permission": "grd.grade.update", "scopes": ["c"]}]}
                """));
    verify(permissions).readForAccount(institution, user);
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void neitherAParameterNorAHeaderNamesAnotherUserOrInstitution() {
    String other = UUID.randomUUID().toString();

    TestApi.Reply reply =
        api.call(
            "GET",
            ROUTE + "?userId=" + other + "&sub=" + other,
            TestAuthority.token(claims),
            Map.of("X-Tenant-Id", other));

    assertThat(reply.status()).isEqualTo(200);
    verify(permissions).readForAccount(institution, user);
  }

  @ParameterizedTest
  @ValueSource(strings = {"ADM", "EST", "REP", "PLT_ADMIN", "CUSTOM:unknown"})
  void anyMemberOfTheInstitutionMayAsk(String role) {
    claims.put("roles", List.of(role));

    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(200);
  }

  @Test
  void aMemberWithoutRolesMayAskToo() {
    claims.remove("roles");

    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(200);
  }

  @Test
  void aTokenOfAnotherInstitutionOrOfNoneIsForbidden() {
    claims.put("tid", UUID.randomUUID().toString());
    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(403);

    claims.remove("tid");
    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(403);

    verifyNoInteractions(permissions);
  }

  @Test
  void asksForCredentials() {
    assertThat(api.call("GET", ROUTE, "").status()).isEqualTo(401);
    verifyNoInteractions(permissions);
  }

  @Test
  void aRevokedTokenIsRejected() {
    when(revocations.find(institution, user))
        .thenReturn(Optional.of(new SessionRevocation(Instant.now().plusSeconds(60))));

    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(401);
    verifyNoInteractions(permissions);
  }

  @ParameterizedTest
  @ValueSource(strings = {"POST", "PUT", "DELETE", "PATCH"})
  void otherMethodsAreDenied(String method) {
    assertThat(api.call(method, ROUTE, TestAuthority.token(claims)).status()).isEqualTo(403);
    verifyNoInteractions(permissions);
  }

  @Test
  void aStorageFailureAnswers503() {
    when(permissions.readForAccount(any(), any()))
        .thenThrow(new ServiceUnavailableException("down"));

    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(503);
  }
}

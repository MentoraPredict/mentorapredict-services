package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase.DirectPermissionsResult;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase.DirectPermissionsResult.Status;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase.Requested;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import ec.edu.mentora.idn.domain.role.DirectPermission.Effect;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

/** Contract of the direct permissions and denials of a user. */
@ConfiguredApiTest
class UserPermissionRoutesTest {
  private static final UUID USER = UUID.randomUUID();
  private static final String ROUTE = "/v1/users/" + USER + "/permissions";
  private static final String GRANT = ROUTE + "/grants/grd.grade.read";
  private static final String DENIAL = ROUTE + "/denials/grd.grade.read";

  @Autowired private TestApi api;
  @MockitoBean private UserPermissionUseCase permissions;

  private final UUID institution = TestInstallation.INSTITUTION;
  private final Map<String, Object> claims = TestAuthority.claims(institution);
  private final UUID administrator = UUID.randomUUID();

  @BeforeEach
  void signIn() {
    claims.put("sub", administrator.toString());
  }

  @Test
  void listsGrantsAndDenialsApartWithTheScopesTheyCover() {
    when(permissions.read(institution, USER))
        .thenReturn(
            DirectPermissionsResult.done(
                List.of(
                    new DirectPermission(Effect.DENY, "grd.grade.update", Set.of()),
                    new DirectPermission(Effect.GRANT, "grd.grade.read", Set.of(Scope.TUTORED)))));

    TestApi.Reply reply = api.call("GET", ROUTE, TestAuthority.token(claims));

    assertThat(reply.status()).isEqualTo(200);
    JsonMapper json = JsonMapper.builder().build();
    assertThat(json.readTree(reply.body()))
        .isEqualTo(
            json.readTree(
                """
                {"userId": "USER",
                 "grants": [{"permission": "grd.grade.read", "scopes": ["t"]}],
                 "denials": [{"permission": "grd.grade.update", "scopes": ["c"]}]}
                """
                    .replace("USER", USER.toString())));
  }

  @Test
  void takesThePermissionFromThePathAndTheScopesFromTheBody() {
    when(permissions.put(any(), any(), any())).thenReturn(DirectPermissionsResult.done(List.of()));
    when(permissions.remove(any(), any(), any(), any()))
        .thenReturn(DirectPermissionsResult.done(List.of()));

    assertThat(send("PUT", GRANT, "{\"scopes\": [\"c\", \"t\"]}").status()).isEqualTo(200);
    assertThat(send("PUT", DENIAL, "{}").status()).isEqualTo(200);
    assertThat(send("PUT", GRANT, "{\"scopes\": null}").status()).isEqualTo(200);
    assertThat(send("DELETE", GRANT, "").status()).isEqualTo(200);
    assertThat(send("DELETE", DENIAL, "").status()).isEqualTo(200);

    verify(permissions)
        .put(
            institution,
            USER,
            new Requested(Effect.GRANT, "grd.grade.read", Set.of("c", "t"), administrator));
    verify(permissions)
        .put(
            institution,
            USER,
            new Requested(Effect.DENY, "grd.grade.read", Set.of(), administrator));
    verify(permissions)
        .put(
            institution,
            USER,
            new Requested(Effect.GRANT, "grd.grade.read", Set.of(), administrator));
    verify(permissions).remove(institution, USER, Effect.GRANT, "grd.grade.read");
    verify(permissions).remove(institution, USER, Effect.DENY, "grd.grade.read");
  }

  @Test
  void mapsTheOtherOutcomesToTheDocumentedStatus() {
    when(permissions.remove(any(), any(), any(), any()))
        .thenReturn(
            DirectPermissionsResult.of(Status.UNKNOWN_PERMISSION),
            DirectPermissionsResult.of(Status.INVALID_SCOPE),
            DirectPermissionsResult.of(Status.USER_NOT_FOUND))
        .thenThrow(new ServiceUnavailableException("down"));

    assertThat(send("DELETE", GRANT, "").status()).isEqualTo(422);
    assertThat(send("DELETE", GRANT, "").status()).isEqualTo(422);
    assertThat(send("DELETE", GRANT, "").status()).isEqualTo(404);
    assertThat(send("DELETE", GRANT, "").status()).isEqualTo(503);
  }

  @ParameterizedTest
  @CsvSource({
    "GET,''",
    "PUT,/grants/aud.log.read",
    "PUT,/denials/aud.log.read",
    "DELETE,/grants/aud.log.read",
    "DELETE,/denials/aud.log.read"
  })
  void somebodyWhoDoesNotAdministerCannotSeeOrChangeThem(String method, String path) {
    claims.put("roles", List.of("AUT", "DOC", "PLT_ADMIN"));

    assertThat(send(method, ROUTE + path, "{}").status()).isEqualTo(403);
    verifyNoInteractions(permissions);
  }

  private TestApi.Reply send(String method, String path, String body) {
    String token = TestAuthority.token(claims);
    return method.equals("PUT")
        ? api.put(path, token, Map.of(), body)
        : api.call(method, path, token);
  }
}

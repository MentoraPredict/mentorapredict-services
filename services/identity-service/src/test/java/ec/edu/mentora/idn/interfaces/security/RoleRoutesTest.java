package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.CreateCustomRoleResult;
import ec.edu.mentora.idn.application.port.in.role.CreateCustomRoleResult.Status;
import ec.edu.mentora.idn.application.port.in.role.CreateCustomRoleUseCase;
import ec.edu.mentora.idn.application.port.in.role.ListCustomRolesUseCase;
import ec.edu.mentora.idn.domain.role.CustomRole;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Contract and role checks of the custom role and permission routes. */
@ConfiguredApiTest
class RoleRoutesTest {
  private static final String BODY =
      "{\"name\":\"Area coordinator\",\"permissions\":[\"grd.grade.read\",\"att.attendance.read\"]}";

  @Autowired private TestApi api;
  @MockitoBean private CreateCustomRoleUseCase create;
  @MockitoBean private ListCustomRolesUseCase list;

  private final UUID institution = TestInstallation.INSTITUTION;
  private final Map<String, Object> claims = TestAuthority.claims(institution);

  @Test
  void anAdministratorReadsTheCatalogue() {
    TestApi.Reply reply = api.call("GET", "/v1/permissions", TestAuthority.token(claims));

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body()).contains("\"idn.role.manage\"").contains("\"grd.grade.read\"");
  }

  @Test
  void createsARoleForTheInstitutionInTheToken() {
    UUID id = UUID.randomUUID();
    CustomRole role = new CustomRole(id, "Area coordinator", Set.of("grd.grade.read"));
    when(create.execute(any(), any(), any())).thenReturn(CreateCustomRoleResult.created(role));
    String other = UUID.randomUUID().toString();

    TestApi.Reply reply =
        api.post("/v1/roles", TestAuthority.token(claims), Map.of("X-Tenant-Id", other), BODY);

    assertThat(reply.status()).isEqualTo(201);
    assertThat(reply.body())
        .contains("\"token\":\"CUSTOM:" + id + "\"")
        .contains("\"permissions\":[\"grd.grade.read\"]");
    verify(create)
        .execute(institution, "Area coordinator", List.of("grd.grade.read", "att.attendance.read"));
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void aPermissionOutsideTheCatalogueAnswers422AndNamesIt() {
    when(create.execute(any(), any(), any()))
        .thenReturn(CreateCustomRoleResult.unknownPermissions(List.of("root.all.do")));

    TestApi.Reply reply = api.post("/v1/roles", TestAuthority.token(claims), Map.of(), BODY);

    assertThat(reply.status()).isEqualTo(422);
    assertThat(reply.body()).contains("\"unknownPermissions\":[\"root.all.do\"]");
  }

  @Test
  void mapsTheOtherOutcomesToTheDocumentedStatus() {
    when(create.execute(any(), any(), any()))
        .thenReturn(
            CreateCustomRoleResult.of(Status.INVALID), CreateCustomRoleResult.of(Status.NAME_TAKEN))
        .thenThrow(new ServiceUnavailableException("down"));
    String token = TestAuthority.token(claims);

    assertThat(api.post("/v1/roles", token, Map.of(), BODY).status()).isEqualTo(400);
    assertThat(api.post("/v1/roles", token, Map.of(), BODY).status()).isEqualTo(409);
    assertThat(api.post("/v1/roles", token, Map.of(), BODY).status()).isEqualTo(503);
  }

  @Test
  void listsTheRolesOfTheInstitution() {
    UUID id = UUID.randomUUID();
    when(list.execute(institution))
        .thenReturn(List.of(new CustomRole(id, "Area coordinator", Set.of("grd.grade.read"))));

    TestApi.Reply reply = api.call("GET", "/v1/roles", TestAuthority.token(claims));

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body()).contains("\"name\":\"Area coordinator\"");
  }

  @Test
  void aStorageFailureWhenListingAnswers503() {
    when(list.execute(any())).thenThrow(new ServiceUnavailableException("down"));

    assertThat(api.call("GET", "/v1/roles", TestAuthority.token(claims)).status()).isEqualTo(503);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{}",
        "{\"name\":\"Role\"}",
        "{\"name\":\"Role\",\"permissions\":[]}",
        "{\"name\":\"\",\"permissions\":[\"grd.grade.read\"]}",
        "{\"name\":\"Role\",\"permissions\":\"grd.grade.read\"}",
        "not json"
      })
  void aMalformedRequestIsRejectedBeforeTheUseCase(String body) {
    assertThat(api.post("/v1/roles", TestAuthority.token(claims), Map.of(), body).status())
        .isEqualTo(400);

    verifyNoInteractions(create);
  }

  @ParameterizedTest
  @ValueSource(strings = {"AUT", "SEC", "DOC", "EST", "REP", "PLT_ADMIN", "PLT_SUPPORT", "adm"})
  void otherRolesCannotDefineOrReadRoles(String role) {
    claims.put("roles", List.of(role));
    String token = TestAuthority.token(claims);

    assertThat(api.post("/v1/roles", token, Map.of(), BODY).status()).isEqualTo(403);
    assertThat(api.call("GET", "/v1/roles", token).status()).isEqualTo(403);
    assertThat(api.call("GET", "/v1/permissions", token).status()).isEqualTo(403);

    verifyNoInteractions(create, list);
  }

  @Test
  void aCustomRoleOfTheTokenDoesNotGrantAdministration() {
    claims.put("roles", List.of("CUSTOM:" + UUID.randomUUID()));

    assertThat(api.post("/v1/roles", TestAuthority.token(claims), Map.of(), BODY).status())
        .isEqualTo(403);
    verifyNoInteractions(create);
  }

  @Test
  void anAdministratorWithoutAnInstitutionIsForbidden() {
    claims.remove("tid");

    assertThat(api.post("/v1/roles", TestAuthority.token(claims), Map.of(), BODY).status())
        .isEqualTo(403);
    verifyNoInteractions(create);
  }

  @Test
  void theRoutesAskForCredentials() {
    assertThat(api.post("/v1/roles", "", Map.of(), BODY).status()).isEqualTo(401);
    assertThat(api.call("GET", "/v1/roles", "").status()).isEqualTo(401);
    assertThat(api.call("GET", "/v1/permissions", "").status()).isEqualTo(401);
  }

  @ParameterizedTest
  @ValueSource(strings = {"PUT", "DELETE", "PATCH"})
  void otherMethodsAreDenied(String method) {
    assertThat(api.call(method, "/v1/roles", TestAuthority.token(claims)).status()).isEqualTo(403);
    assertThat(api.call("POST", "/v1/permissions", TestAuthority.token(claims)).status())
        .isEqualTo(403);
  }
}

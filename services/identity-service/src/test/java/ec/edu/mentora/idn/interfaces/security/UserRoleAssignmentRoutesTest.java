package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.AssignUserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.role.RemoveUserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.role.UserRolesResult;
import ec.edu.mentora.idn.application.port.in.role.UserRolesResult.Status;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Contract of giving and taking roles. */
@ConfiguredApiTest
class UserRoleAssignmentRoutesTest {
  private static final UUID USER = UUID.randomUUID();
  private static final String CUSTOM = "CUSTOM:" + UUID.randomUUID();
  private static final String ROUTE = "/v1/users/" + USER + "/roles/";

  @Autowired private TestApi api;
  @MockitoBean private AssignUserRoleUseCase assign;
  @MockitoBean private RemoveUserRoleUseCase remove;

  private final UUID institution = TestInstallation.INSTITUTION;
  private final Map<String, Object> claims = TestAuthority.claims(institution);

  @Test
  void givesAndTakesACustomRoleNamedInThePath() {
    when(assign.execute(any(), any(), any())).thenReturn(UserRolesResult.done(List.of(CUSTOM)));
    when(remove.execute(any(), any(), any())).thenReturn(UserRolesResult.done(List.of()));

    assertThat(send("PUT", CUSTOM).body()).contains(CUSTOM);
    assertThat(send("DELETE", CUSTOM).body()).contains("\"roles\":[]");

    verify(assign).execute(institution, USER, CUSTOM);
    verify(remove).execute(institution, USER, CUSTOM);
  }

  @Test
  void mapsTheOtherOutcomesToTheDocumentedStatus() {
    when(remove.execute(any(), any(), any()))
        .thenReturn(
            UserRolesResult.of(Status.UNKNOWN_ROLE), UserRolesResult.of(Status.USER_NOT_FOUND))
        .thenThrow(new ServiceUnavailableException("down"));

    assertThat(send("DELETE", "DOC").status()).isEqualTo(422);
    assertThat(send("DELETE", "DOC").status()).isEqualTo(404);
    assertThat(send("DELETE", "DOC").status()).isEqualTo(503);
  }

  @ParameterizedTest
  @ValueSource(strings = {"PUT", "DELETE"})
  void somebodyWhoDoesNotAdministerCannotChangeThem(String method) {
    claims.put("roles", List.of("DOC", "PLT_ADMIN"));

    assertThat(send(method, "ADM").status()).isEqualTo(403);
    verifyNoInteractions(assign, remove);
  }

  private TestApi.Reply send(String method, String role) {
    return api.call(method, ROUTE + role, TestAuthority.token(claims));
  }
}

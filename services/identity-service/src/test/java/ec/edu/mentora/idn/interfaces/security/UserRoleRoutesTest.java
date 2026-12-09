package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.ReadUserRolesUseCase;
import ec.edu.mentora.idn.application.port.in.role.UserRolesResult;
import ec.edu.mentora.idn.application.port.in.role.UserRolesResult.Status;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Contract of reading the roles of a user. */
@ConfiguredApiTest
class UserRoleRoutesTest {
  private static final UUID USER = UUID.randomUUID();
  private static final String ROUTE = "/v1/users/" + USER + "/roles";

  @Autowired private TestApi api;
  @MockitoBean private ReadUserRolesUseCase read;

  private final UUID institution = TestInstallation.INSTITUTION;
  private final Map<String, Object> claims = TestAuthority.claims(institution);

  @Test
  void anAdministratorReadsTheRolesInTheInstitutionOfTheToken() {
    when(read.execute(any(), any())).thenReturn(UserRolesResult.done(List.of("DOC")));

    TestApi.Reply reply = api.call("GET", ROUTE, TestAuthority.token(claims));

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body()).contains("\"userId\":\"" + USER + "\"", "\"roles\":[\"DOC\"]");
    verify(read).execute(institution, USER);
  }

  @Test
  void mapsTheOtherOutcomesToTheDocumentedStatus() {
    when(read.execute(any(), any()))
        .thenReturn(UserRolesResult.of(Status.USER_NOT_FOUND))
        .thenThrow(new ServiceUnavailableException("down"));
    String token = TestAuthority.token(claims);

    assertThat(api.call("GET", ROUTE, token).status()).isEqualTo(404);
    assertThat(api.call("GET", ROUTE, token).status()).isEqualTo(503);
  }

  @Test
  void somebodyWhoDoesNotAdministerCannotReadThem() {
    claims.put("roles", List.of("DOC"));

    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(403);
    verifyNoInteractions(read);
  }
}

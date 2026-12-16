package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.PermissionDenialUseCase;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase.DirectPermissionsResult;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** A denial closes an administrator route to the person it was denied to. */
@ConfiguredApiTest
class DeniedPermissionTest {
  private static final UUID ADMINISTRATOR = UUID.randomUUID();
  private static final String ROUTE = "/v1/users/" + UUID.randomUUID() + "/permissions";

  @Autowired private TestApi api;
  @MockitoBean private PermissionDenialUseCase denials;
  @MockitoBean private UserPermissionUseCase permissions;

  private final Map<String, Object> claims = TestAuthority.claims(TestInstallation.INSTITUTION);

  @BeforeEach
  void signIn() {
    claims.put("sub", ADMINISTRATOR.toString());
  }

  @Test
  void refusesTheRouteWhosePermissionIsDenied() {
    when(denials.isDenied(TestInstallation.INSTITUTION, ADMINISTRATOR, "idn.grant.read"))
        .thenReturn(true);

    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(403);
    verifyNoInteractions(permissions);
  }

  @Test
  void asksForThePermissionOfTheRouteAndTheMethod() {
    when(permissions.remove(any(), any(), any(), any()))
        .thenReturn(DirectPermissionsResult.done(List.of()));

    api.call("DELETE", ROUTE + "/denials/aud.log.read", TestAuthority.token(claims));

    verify(denials).isDenied(TestInstallation.INSTITUTION, ADMINISTRATOR, "idn.grant.delete");
  }

  @Test
  void doesNotServeTheRouteWhenTheDenialsCannotBeRead() {
    when(denials.isDenied(any(), any(), any())).thenThrow(new ServiceUnavailableException("down"));

    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(503);
    verifyNoInteractions(permissions);
  }

  @Test
  void doesNotAskAboutSomebodyTheRoleAlreadyRefuses() {
    claims.put("roles", List.of("DOC"));

    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(403);
    verifyNoInteractions(denials);
  }
}

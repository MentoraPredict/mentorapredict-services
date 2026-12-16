package ec.edu.mentora.idn.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** A suspended institution opens and renews no session, whatever the roles of the user. */
class SuspendedInstitutionTest {
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final UserRoleStorePort roles = mock(UserRoleStorePort.class);
  private final AdmittedRoles admitted =
      new AdmittedRoles(roles, new AdmittedRoles.SignInPolicy(true));

  @Test
  void nobodyGetsASessionWhileTheInstitutionIsSuspended() {
    SessionIssuer issuer =
        new SessionIssuer(admitted, mock(SessionTokens.class), Clock.systemUTC(), id -> true);

    assertThat(issuer.rolesFor(institution, user, SessionSource.OWN_PASSWORD)).isEmpty();
    verifyNoInteractions(roles);
  }

  @Test
  void anActiveInstitutionAdmitsTheRolesTheUserHas() {
    when(roles.find(any(), any())).thenReturn(Optional.of(Set.of("DOC")));
    SessionIssuer issuer =
        new SessionIssuer(admitted, mock(SessionTokens.class), Clock.systemUTC(), id -> false);

    assertThat(issuer.rolesFor(institution, user, SessionSource.OWN_PASSWORD))
        .hasValueSatisfying(held -> assertThat(held.roles()).containsExactly("DOC"));
  }
}

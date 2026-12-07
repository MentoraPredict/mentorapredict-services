package ec.edu.mentora.idn.application.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.UserRolesResult;
import ec.edu.mentora.idn.application.port.in.role.UserRolesResult.Status;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RemoveUserRoleTest {
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final InMemoryUserRoleStore store = new InMemoryUserRoleStore(institution);
  private final List<UUID> revoked = new ArrayList<>();
  private RevokeUserSessionsResult revocation = RevokeUserSessionsResult.revoked(Instant.EPOCH);
  private boolean unreachable;
  private final RemoveUserRole remove =
      new RemoveUserRole(
          store,
          new NoCustomRoles(),
          (id, userId) -> {
            if (unreachable) {
              throw new ServiceUnavailableException("down");
            }
            revoked.add(userId);
            return revocation;
          });

  @BeforeEach
  void registerATeacherWhoAdministers() {
    store.register(user, "ADM", "DOC");
  }

  @Test
  void takesTheRoleAndEndsTheSessions() {
    UserRolesResult result = remove.execute(institution, user, "ADM");

    assertThat(result.roles()).containsExactly("DOC");
    assertThat(revoked).containsExactly(user);
  }

  @Test
  void keepsTheRoleWhenTheSessionsCannotBeEnded() {
    unreachable = true;

    assertThatThrownBy(() -> remove.execute(institution, user, "ADM"))
        .isInstanceOf(ServiceUnavailableException.class);
    assertThat(store.find(institution, user).orElseThrow()).contains("ADM");
  }

  @Test
  void keepsTheRoleWhenTheUserIsGoneBeforeTheirSessionsEnd() {
    revocation = RevokeUserSessionsResult.of(RevokeUserSessionsResult.Status.USER_NOT_FOUND);

    assertThat(remove.execute(institution, user, "ADM").status()).isEqualTo(Status.USER_NOT_FOUND);
    assertThat(store.find(institution, user).orElseThrow()).contains("ADM");
  }

  @Test
  void aRoleTheUserLacksEndsNothing() {
    assertThat(remove.execute(institution, user, "EST").roles()).containsExactly("ADM", "DOC");
    assertThat(remove.execute(institution, user, "NOPE").status()).isEqualTo(Status.UNKNOWN_ROLE);
    assertThat(revoked).isEmpty();
  }

  @Test
  void anUnknownUserOrAStorageFailureEndsNothing() {
    assertThat(remove.execute(institution, UUID.randomUUID(), "ADM").status())
        .isEqualTo(Status.USER_NOT_FOUND);
    store.goDown();

    assertThatThrownBy(() -> remove.execute(institution, user, "ADM"))
        .isInstanceOf(ServiceUnavailableException.class);
    assertThat(revoked).isEmpty();
  }
}

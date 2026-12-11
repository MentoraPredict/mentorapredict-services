package ec.edu.mentora.idn.application.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.UserRoleUseCase.RolesResult;
import ec.edu.mentora.idn.application.port.in.role.UserRoleUseCase.RolesResult.Status;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase.RevokeUserSessionsResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class UserRolesTest {

  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final InMemoryUserRoleStore store = new InMemoryUserRoleStore(institution);
  private final List<UUID> revoked = new ArrayList<>();
  private RevokeUserSessionsResult revocation = RevokeUserSessionsResult.revoked(Instant.EPOCH);
  private boolean unreachable;
  private final UserRoles roles =
      new UserRoles(store, new NoCustomRoles(), new RecordedRevocation());

  @Test
  void addsARoleOnceAndAnswersThemInOrder() {
    store.register(user, "DOC");
    roles.assign(institution, user, "ADM");

    RolesResult result = roles.assign(institution, user, "ADM");

    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(result.roles()).containsExactly("ADM", "DOC");
    assertThat(roles.read(institution, user)).isEqualTo(result);
  }

  @Test
  void refusesAPlatformRole() {
    store.register(user, "DOC");

    assertThat(roles.assign(institution, user, "PLT_ADMIN").status())
        .isEqualTo(Status.UNKNOWN_ROLE);
    assertThat(roles.read(institution, user).roles()).containsExactly("DOC");
  }

  @Test
  void anotherInstitutionDoesNotSeeTheUser() {
    store.register(user, "DOC");

    assertThat(roles.assign(UUID.randomUUID(), user, "ADM").status())
        .isEqualTo(Status.USER_NOT_FOUND);
    assertThat(roles.read(UUID.randomUUID(), user).status()).isEqualTo(Status.USER_NOT_FOUND);
  }

  @Test
  void aStorageFailureIsNotHidden() {
    store.register(user, "DOC");
    store.goDown();

    assertThatThrownBy(() -> roles.assign(institution, user, "ADM"))
        .isInstanceOf(ServiceUnavailableException.class);
    assertThatThrownBy(() -> roles.read(institution, user))
        .isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void takesTheRoleAndEndsTheSessions() {
    store.register(user, "ADM", "DOC");

    RolesResult result = roles.remove(institution, user, "ADM");

    assertThat(result.roles()).containsExactly("DOC");
    assertThat(revoked).containsExactly(user);
  }

  @Test
  void keepsTheRoleWhenTheSessionsCannotBeEnded() {
    store.register(user, "ADM", "DOC");
    unreachable = true;

    assertThatThrownBy(() -> roles.remove(institution, user, "ADM"))
        .isInstanceOf(ServiceUnavailableException.class);

    assertThat(store.find(institution, user).orElseThrow()).contains("ADM");
  }

  @Test
  void keepsTheRoleWhenTheUserIsGoneBeforeTheirSessionsEnd() {
    store.register(user, "ADM", "DOC");
    revocation = RevokeUserSessionsResult.of(RevokeUserSessionsResult.Status.USER_NOT_FOUND);

    assertThat(roles.remove(institution, user, "ADM").status()).isEqualTo(Status.USER_NOT_FOUND);

    assertThat(store.find(institution, user).orElseThrow()).contains("ADM");
  }

  @Test
  void aRoleTheUserLacksEndsNothing() {
    store.register(user, "ADM", "DOC");

    assertThat(roles.remove(institution, user, "EST").roles()).containsExactly("ADM", "DOC");
    assertThat(roles.remove(institution, user, "NOPE").status()).isEqualTo(Status.UNKNOWN_ROLE);
    assertThat(revoked).isEmpty();
  }

  @Test
  void anUnknownUserOrAStorageFailureEndsNothing() {
    store.register(user, "ADM", "DOC");

    assertThat(roles.remove(institution, UUID.randomUUID(), "ADM").status())
        .isEqualTo(Status.USER_NOT_FOUND);
    store.goDown();
    assertThatThrownBy(() -> roles.remove(institution, user, "ADM"))
        .isInstanceOf(ServiceUnavailableException.class);

    assertThat(revoked).isEmpty();
  }

  /** Records the users whose sessions were ended, and fails when the sessions cannot be reached. */
  private final class RecordedRevocation implements SessionRevocationUseCase {
    @Override
    public RevokeUserSessionsResult revoke(UUID institutionId, UUID userId) {
      if (unreachable) {
        throw new ServiceUnavailableException("down");
      }
      revoked.add(userId);
      return revocation;
    }

    @Override
    public boolean isRevoked(
        UUID institutionId, UUID userId, @Nullable Instant issuedAt, @Nullable UUID sessionId) {
      return false;
    }
  }
}

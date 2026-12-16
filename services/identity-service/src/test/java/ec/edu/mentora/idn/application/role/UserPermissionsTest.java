package ec.edu.mentora.idn.application.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase.DirectPermissionsResult;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase.DirectPermissionsResult.Status;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase.Requested;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import ec.edu.mentora.idn.domain.role.DirectPermission.Effect;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UserPermissionsTest {

  private static final String READ = "grd.grade.read";

  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final InMemoryUserRoleStore store = new InMemoryUserRoleStore(institution);
  private final List<UUID> revoked = new ArrayList<>();
  private boolean unreachable;
  private final UUID administrator = UUID.randomUUID();
  private final UserIdentityStorePort identities = mock(UserIdentityStorePort.class);
  private final UserPermissions permissions =
      new UserPermissions(store, new RecordedRevocation(), identities);

  @Test
  void aNewDenialEndsTheSessionsAndRepeatingItDoesNot() {
    store.register(user, "DOC");

    DirectPermissionsResult result = put(Effect.DENY, READ);
    put(Effect.DENY, READ);

    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(result.permissions())
        .containsExactly(new DirectPermission(Effect.DENY, READ, Set.of()));
    assertThat(permissions.read(institution, user).permissions()).isEqualTo(result.permissions());
    assertThat(revoked).containsExactly(user);
  }

  @Test
  void aDenialOnlyEndsTheSessionsAgainWhenItReachesMore() {
    store.register(user, "DOC");
    put(Effect.DENY, READ, "c");

    put(Effect.DENY, READ);
    assertThat(revoked).hasSize(2);

    put(Effect.DENY, READ, "t");
    assertThat(revoked).hasSize(2);
  }

  @Test
  void aGrantEndsTheSessionsOnlyWhenItLosesAScope() {
    store.register(user, "DOC");

    put(Effect.GRANT, READ, "c");
    put(Effect.GRANT, READ, "c", "t");
    assertThat(revoked).isEmpty();

    put(Effect.GRANT, READ, "t");
    assertThat(revoked).containsExactly(user);
  }

  @Test
  void removingAGrantEndsTheSessionsAndRemovingADenialDoesNot() {
    store.register(user, "DOC");
    put(Effect.DENY, READ);
    put(Effect.GRANT, READ, "c");
    revoked.clear();

    permissions.remove(institution, user, Effect.DENY, READ);
    assertThat(revoked).isEmpty();

    DirectPermissionsResult result = permissions.remove(institution, user, Effect.GRANT, READ);
    assertThat(revoked).containsExactly(user);
    assertThat(result.permissions()).isEmpty();

    assertThat(permissions.remove(institution, user, Effect.GRANT, READ).status())
        .isEqualTo(Status.DONE);
    assertThat(revoked).hasSize(1);
  }

  @Test
  void keepsWhatWasThereWhenTheSessionsCannotBeEnded() {
    store.register(user, "DOC");
    put(Effect.GRANT, READ, "c");
    unreachable = true;

    assertThatThrownBy(() -> put(Effect.DENY, READ))
        .isInstanceOf(ServiceUnavailableException.class);
    assertThatThrownBy(() -> permissions.remove(institution, user, Effect.GRANT, READ))
        .isInstanceOf(ServiceUnavailableException.class);

    assertThat(permissions.read(institution, user).permissions())
        .containsExactly(new DirectPermission(Effect.GRANT, READ, Set.of(Scope.CLASSES)));
  }

  @Test
  void aGrantNamesItsScopes() {
    store.register(user, "DOC");

    assertThat(put(Effect.GRANT, READ).status()).isEqualTo(Status.INVALID_SCOPE);
    assertThat(permissions.read(institution, user).permissions()).isEmpty();
  }

  @Test
  void aChangeMadeMeanwhileIsReadAgainBeforeDecidingWhetherToEndTheSessions() {
    store.register(user, "DOC");
    DirectPermission other =
        new DirectPermission(Effect.GRANT, READ, Set.of(Scope.CLASSES, Scope.TUTORED));
    store.changeBeforeNextPut(() -> store.keepDirect(institution, user, other, null));

    DirectPermissionsResult result = put(Effect.GRANT, READ, "c");

    assertThat(revoked).containsExactly(user);
    assertThat(result.permissions())
        .containsExactly(new DirectPermission(Effect.GRANT, READ, Set.of(Scope.CLASSES)));
    assertThat(permissions.read(institution, user).permissions()).isEqualTo(result.permissions());
  }

  @ParameterizedTest
  @ValueSource(strings = {"wel.case.read", "peo.person-sensitive.read"})
  void whatOnlyABaseRoleHoldsCannotBeGivenButCanBeDenied(String restricted) {
    store.register(user, "DEC");

    assertThat(put(Effect.GRANT, restricted).status()).isEqualTo(Status.UNKNOWN_PERMISSION);
    assertThat(put(Effect.DENY, restricted).status()).isEqualTo(Status.DONE);
  }

  @ParameterizedTest
  @ValueSource(strings = {"grd.grade.delete", "plt.anything.read", ""})
  void aPermissionNoRoleHasIsRefused(String unknown) {
    store.register(user, "DOC");

    assertThat(put(Effect.GRANT, unknown).status()).isEqualTo(Status.UNKNOWN_PERMISSION);
    assertThat(put(Effect.DENY, unknown).status()).isEqualTo(Status.UNKNOWN_PERMISSION);
    assertThat(permissions.remove(institution, user, Effect.DENY, unknown).status())
        .isEqualTo(Status.UNKNOWN_PERMISSION);
    assertThat(revoked).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"p", "i", "x", "ct"})
  void aScopeBeyondTheMatrixIsRefused(String scope) {
    store.register(user, "DOC");

    assertThat(put(Effect.GRANT, "grd.grade.update", scope).status())
        .isEqualTo(Status.INVALID_SCOPE);
    assertThat(permissions.read(institution, user).permissions()).isEmpty();
  }

  @Test
  void anotherInstitutionDoesNotSeeTheUser() {
    store.register(user, "DOC");
    UUID other = UUID.randomUUID();

    assertThat(permissions.read(other, user).status()).isEqualTo(Status.USER_NOT_FOUND);
    assertThat(
            permissions
                .put(other, user, new Requested(Effect.DENY, READ, Set.of(), administrator))
                .status())
        .isEqualTo(Status.USER_NOT_FOUND);
    assertThat(permissions.remove(other, user, Effect.DENY, READ).status())
        .isEqualTo(Status.USER_NOT_FOUND);
    assertThat(revoked).isEmpty();
  }

  @Test
  void anAdministratorKeepsTheScopesItNamed() {
    store.register(user, "SEC");

    assertThat(put(Effect.GRANT, READ, "i").permissions())
        .containsExactly(new DirectPermission(Effect.GRANT, READ, Set.of(Scope.INSTITUTION)));
  }

  @Test
  void nobodyDeniesAPermissionToThemselves() {
    store.register(user, "ADM");
    UUID account = UUID.randomUUID();
    when(identities.findUser(
            institution, ReadEffectivePermissions.ownAccount(institution, account)))
        .thenReturn(Optional.of(user));

    for (UUID self : List.of(user, account)) {
      assertThat(
              permissions
                  .put(institution, user, new Requested(Effect.DENY, READ, Set.of(), self))
                  .status())
          .isEqualTo(Status.OWN_PERMISSION);
    }
    assertThat(permissions.read(institution, user).permissions()).isEmpty();
    assertThat(revoked).isEmpty();
  }

  private DirectPermissionsResult put(Effect effect, String permission, String... scopes) {
    return permissions.put(
        institution, user, new Requested(effect, permission, Set.of(scopes), administrator));
  }

  /** Records the users whose sessions were ended, and fails when the sessions cannot be reached. */
  private final class RecordedRevocation implements SessionRevocationUseCase {
    @Override
    public RevokeUserSessionsResult revoke(UUID institutionId, UUID userId) {
      if (unreachable) {
        throw new ServiceUnavailableException("down");
      }
      revoked.add(userId);
      return RevokeUserSessionsResult.revoked(Instant.EPOCH);
    }

    @Override
    public boolean isRevoked(
        UUID institutionId, UUID userId, @Nullable Instant issuedAt, @Nullable UUID sessionId) {
      return false;
    }
  }
}

package ec.edu.mentora.idn.application.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase.DirectPermissionsResult;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase.Requested;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions;
import ec.edu.mentora.idn.domain.role.CustomRole.PermissionCatalogue;
import ec.edu.mentora.idn.domain.role.DirectPermission.Effect;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** A direct permission that somebody else changes at the same time. */
class ContendedPermissionTest {
  private static final String PERMISSION = "grd.grade.read";

  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final UserRoleStorePort store = mock(UserRoleStorePort.class);
  private final UserPermissions permissions =
      new UserPermissions(
          store, mock(SessionRevocationUseCase.class), mock(UserIdentityStorePort.class));

  private DirectPermissionsResult grant() {
    assertThat(PermissionCatalogue.contains(PERMISSION)).isTrue();
    Set<String> scopes =
        BaseRolePermissions.ceiling(PERMISSION).stream()
            .map(scope -> String.valueOf(scope.code()))
            .collect(Collectors.toSet());
    return permissions.put(
        institution, user, new Requested(Effect.GRANT, PERMISSION, scopes, UUID.randomUUID()));
  }

  @Test
  void itReadsAgainAndWritesOverTheNewValue() {
    when(store.findDirect(institution, user)).thenReturn(Optional.of(List.of()));
    when(store.keepDirect(any(), any(), any(), any())).thenReturn(false).thenReturn(true);

    DirectPermissionsResult result = grant();

    assertThat(result.status()).isEqualTo(DirectPermissionsResult.Status.DONE);
    verify(store, times(2)).keepDirect(any(), any(), any(), any());
  }

  @Test
  void aUserRemovedMeanwhileIsNotFound() {
    when(store.findDirect(institution, user))
        .thenReturn(Optional.of(List.of()))
        .thenReturn(Optional.empty());

    assertThat(grant().status()).isEqualTo(DirectPermissionsResult.Status.USER_NOT_FOUND);
  }

  @Test
  void afterThreeConflictsItGivesUp() {
    when(store.findDirect(institution, user)).thenReturn(Optional.of(List.of()));

    assertThatThrownBy(this::grant).isInstanceOf(ServiceUnavailableException.class);
    verify(store, times(3)).keepDirect(any(), any(), any(), any());
  }

  @Test
  void removingWhatIsNotHeldDoesNothing() {
    when(store.findDirect(institution, user)).thenReturn(Optional.of(List.of()));

    assertThat(permissions.remove(institution, user, Effect.GRANT, PERMISSION).status())
        .isEqualTo(DirectPermissionsResult.Status.DONE);
    assertThat(permissions.remove(institution, user, Effect.GRANT, "a.b.c").status())
        .isEqualTo(DirectPermissionsResult.Status.UNKNOWN_PERMISSION);
    verify(store, never()).dropDirect(any(), any(), any(), any());
  }
}

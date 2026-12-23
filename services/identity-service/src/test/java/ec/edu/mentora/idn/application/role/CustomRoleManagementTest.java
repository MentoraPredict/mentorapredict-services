package ec.edu.mentora.idn.application.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase.CreateResult;
import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase.DeleteOutcome;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort.SaveOutcome;
import ec.edu.mentora.idn.domain.role.CustomRole;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Changing, deleting and listing the custom roles. */
class CustomRoleManagementTest {
  private final UUID institution = UUID.randomUUID();
  private final UUID roleId = UUID.randomUUID();
  private final CustomRoleStorePort store = mock(CustomRoleStorePort.class);
  private final CustomRoles roles = new CustomRoles(store);

  private CreateResult.Status update(String name, String permission) {
    return roles.update(institution, roleId, name, List.of(permission)).status();
  }

  @Test
  void anUnknownPermissionOrABlankNameChangesNothing() {
    assertThat(update("Lead", "root.all.do")).isEqualTo(CreateResult.Status.UNKNOWN_PERMISSIONS);
    assertThat(update("  ", "grd.grade.read")).isEqualTo(CreateResult.Status.INVALID);
    verifyNoInteractions(store);
  }

  @Test
  void aNameTakenByAnotherRoleIsReported() {
    when(store.replace(any(), any())).thenReturn(SaveOutcome.NAME_TAKEN);

    assertThat(update("Lead", "grd.grade.read")).isEqualTo(CreateResult.Status.NAME_TAKEN);
  }

  @Test
  void deletingAnswersWhatTheStoreDid() {
    when(store.delete(institution, roleId)).thenReturn(DeleteOutcome.DELETED);

    assertThat(roles.delete(institution, roleId)).isEqualTo(DeleteOutcome.DELETED);
  }

  @Test
  void theRolesOfTheInstitutionAreListed() {
    CustomRole role = new CustomRole(roleId, "Lead", Set.of("grd.grade.read"));
    when(store.findAll(institution)).thenReturn(List.of(role));

    assertThat(roles.list(institution)).containsExactly(role);
  }
}

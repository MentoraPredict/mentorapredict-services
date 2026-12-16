package ec.edu.mentora.idn.application.role;

import static ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase.CreateResult.Status.CREATED;
import static ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase.CreateResult.Status.INVALID;
import static ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase.CreateResult.Status.NAME_TAKEN;
import static ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase.CreateResult.Status.UNKNOWN_PERMISSIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase.CreateResult;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort.SaveOutcome;
import ec.edu.mentora.idn.domain.role.CustomRole;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CustomRolesTest {
  private final UUID institution = UUID.randomUUID();
  private final CustomRoleStorePort store = mock(CustomRoleStorePort.class);
  private final CustomRoles useCase = new CustomRoles(store);

  @Test
  void createsARoleFromPermissionsOfTheCatalogue() {
    when(store.save(any(), any())).thenReturn(true);

    CreateResult result =
        useCase.create(
            institution, "Area coordinator", List.of("grd.grade.read", "att.attendance.read"));

    assertThat(result.status()).isEqualTo(CREATED);
    ArgumentCaptor<CustomRole> saved = ArgumentCaptor.forClass(CustomRole.class);
    verify(store).save(org.mockito.ArgumentMatchers.eq(institution), saved.capture());
    assertThat(saved.getValue()).isEqualTo(result.role());
    assertThat(saved.getValue().permissions())
        .isEqualTo(Set.of("grd.grade.read", "att.attendance.read"));
  }

  @Test
  void rejectsAnyPermissionThatIsNotInTheCatalogueAndSavesNothing() {
    CreateResult result =
        useCase.create(institution, "Role", List.of("grd.grade.read", "root.all.do", "a.b.c"));

    assertThat(result.status()).isEqualTo(UNKNOWN_PERMISSIONS);
    assertThat(result.unknownPermissions()).containsExactly("a.b.c", "root.all.do");
    verifyNoInteractions(store);
  }

  @Test
  void aRoleWithoutPermissionsOrWithABlankNameIsInvalid() {
    assertThat(useCase.create(institution, "Role", List.of()).status()).isEqualTo(INVALID);
    assertThat(useCase.create(institution, "  ", List.of("grd.grade.read")).status())
        .isEqualTo(INVALID);
    verifyNoInteractions(store);
  }

  @Test
  void aNameAlreadyUsedByTheInstitutionIsNotCreatedAgain() {
    when(store.save(any(), any())).thenReturn(false);

    assertThat(useCase.create(institution, "Role", List.of("grd.grade.read")).status())
        .isEqualTo(NAME_TAKEN);
  }

  @Test
  void doesNotHideThatTheStorageIsDown() {
    when(store.save(any(), any())).thenThrow(new ServiceUnavailableException("down"));

    assertThatThrownBy(() -> useCase.create(institution, "Role", List.of("grd.grade.read")))
        .isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void changesARoleThatExistsAndSaysWhenItDoesNot() {
    UUID role = UUID.randomUUID();
    when(store.replace(any(), any())).thenReturn(SaveOutcome.SAVED, SaveOutcome.NOT_FOUND);

    CreateResult changed = useCase.update(institution, role, "Lead", List.of("grd.grade.read"));

    assertThat(changed.status()).isEqualTo(CreateResult.Status.UPDATED);
    assertThat(changed.role()).isNotNull().extracting(CustomRole::id).isEqualTo(role);
    assertThat(useCase.update(institution, role, "Lead", List.of("grd.grade.read")).status())
        .isEqualTo(CreateResult.Status.NOT_FOUND);
  }
}

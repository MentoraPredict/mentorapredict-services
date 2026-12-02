package ec.edu.mentora.idn.application;

import static ec.edu.mentora.idn.application.port.in.CreateCustomRoleResult.Status.CREATED;
import static ec.edu.mentora.idn.application.port.in.CreateCustomRoleResult.Status.INVALID;
import static ec.edu.mentora.idn.application.port.in.CreateCustomRoleResult.Status.NAME_TAKEN;
import static ec.edu.mentora.idn.application.port.in.CreateCustomRoleResult.Status.UNAVAILABLE;
import static ec.edu.mentora.idn.application.port.in.CreateCustomRoleResult.Status.UNKNOWN_PERMISSIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.CreateCustomRoleResult;
import ec.edu.mentora.idn.application.port.out.CustomRoleStore;
import ec.edu.mentora.idn.domain.CustomRole;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CreateCustomRoleTest {
  private final UUID institution = UUID.randomUUID();
  private final CustomRoleStore store = mock(CustomRoleStore.class);
  private final CreateCustomRole useCase = new CreateCustomRole(store);

  @Test
  void createsARoleFromPermissionsOfTheCatalogue() {
    when(store.save(any(), any())).thenReturn(true);

    CreateCustomRoleResult result =
        useCase.execute(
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
    CreateCustomRoleResult result =
        useCase.execute(institution, "Role", List.of("grd.grade.read", "root.all.do", "a.b.c"));

    assertThat(result.status()).isEqualTo(UNKNOWN_PERMISSIONS);
    assertThat(result.unknownPermissions()).containsExactly("a.b.c", "root.all.do");
    verifyNoInteractions(store);
  }

  @Test
  void aRoleWithoutPermissionsOrWithABlankNameIsInvalid() {
    assertThat(useCase.execute(institution, "Role", List.of()).status()).isEqualTo(INVALID);
    assertThat(useCase.execute(institution, "  ", List.of("grd.grade.read")).status())
        .isEqualTo(INVALID);
    verifyNoInteractions(store);
  }

  @Test
  void aNameAlreadyUsedByTheInstitutionIsNotCreatedAgain() {
    when(store.save(any(), any())).thenReturn(false);

    assertThat(useCase.execute(institution, "Role", List.of("grd.grade.read")).status())
        .isEqualTo(NAME_TAKEN);
  }

  @Test
  void reportsWhenTheStorageIsDown() {
    when(store.save(any(), any())).thenThrow(new IllegalStateException());

    assertThat(useCase.execute(institution, "Role", List.of("grd.grade.read")).status())
        .isEqualTo(UNAVAILABLE);
  }
}

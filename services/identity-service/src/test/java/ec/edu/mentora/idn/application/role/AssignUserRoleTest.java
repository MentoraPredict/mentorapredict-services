package ec.edu.mentora.idn.application.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.UserRolesResult;
import ec.edu.mentora.idn.application.port.in.role.UserRolesResult.Status;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AssignUserRoleTest {
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final InMemoryUserRoleStore store = new InMemoryUserRoleStore(institution);
  private final AssignUserRole assign = new AssignUserRole(store, new NoCustomRoles());
  private final ReadUserRoles read = new ReadUserRoles(store);

  @BeforeEach
  void registerATeacher() {
    store.register(user, "DOC");
  }

  @Test
  void addsARoleOnceAndAnswersThemInOrder() {
    assign.execute(institution, user, "ADM");
    UserRolesResult result = assign.execute(institution, user, "ADM");

    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(result.roles()).containsExactly("ADM", "DOC");
    assertThat(read.execute(institution, user)).isEqualTo(result);
  }

  @Test
  void refusesAPlatformRole() {
    assertThat(assign.execute(institution, user, "PLT_ADMIN").status())
        .isEqualTo(Status.UNKNOWN_ROLE);
    assertThat(read.execute(institution, user).roles()).containsExactly("DOC");
  }

  @Test
  void anotherInstitutionDoesNotSeeTheUser() {
    assertThat(assign.execute(UUID.randomUUID(), user, "ADM").status())
        .isEqualTo(Status.USER_NOT_FOUND);
    assertThat(read.execute(UUID.randomUUID(), user).status()).isEqualTo(Status.USER_NOT_FOUND);
  }

  @Test
  void aStorageFailureIsNotHidden() {
    store.goDown();

    assertThatThrownBy(() -> assign.execute(institution, user, "ADM"))
        .isInstanceOf(ServiceUnavailableException.class);
    assertThatThrownBy(() -> read.execute(institution, user))
        .isInstanceOf(ServiceUnavailableException.class);
  }
}

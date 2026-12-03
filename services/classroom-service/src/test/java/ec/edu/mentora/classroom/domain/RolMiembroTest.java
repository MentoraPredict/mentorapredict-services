package ec.edu.mentora.classroom.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;

/** The database only stores two roles, so anything else must be rejected when reading a row. */
@SuppressWarnings("NullAway") // The null case is the behaviour under test.
class RolMiembroTest {

  @Test
  void parsesATeacher() {
    assertThat(RolMiembro.fromDatabase("DOCENTE")).isEqualTo(RolMiembro.DOCENTE);
  }

  @Test
  void parsesAStudent() {
    assertThat(RolMiembro.fromDatabase("ESTUDIANTE")).isEqualTo(RolMiembro.ESTUDIANTE);
  }

  @Test
  void rejectsAValueOutsideTheSchema() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> RolMiembro.fromDatabase("TUTOR"))
        .withMessageContaining("TUTOR");
  }

  @Test
  void rejectsANullValue() {
    assertThatNullPointerException()
        .isThrownBy(() -> RolMiembro.fromDatabase(null))
        .withMessage("value");
  }
}

package ec.edu.mentora.classroom.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;

/** The database only stores two values, so anything else must be rejected when reading a row. */
@SuppressWarnings("NullAway") // The null case is the behaviour under test.
class EstadoAulaTest {

  @Test
  void parsesAnActiveClassroom() {
    assertThat(EstadoAula.fromDatabase("ACTIVA")).isEqualTo(EstadoAula.ACTIVA);
  }

  @Test
  void parsesAnArchivedClassroom() {
    assertThat(EstadoAula.fromDatabase("ARCHIVADA")).isEqualTo(EstadoAula.ARCHIVADA);
  }

  @Test
  void rejectsAValueOutsideTheSchema() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> EstadoAula.fromDatabase("PAUSADA"))
        .withMessageContaining("PAUSADA");
  }

  @Test
  void rejectsANullValue() {
    assertThatNullPointerException()
        .isThrownBy(() -> EstadoAula.fromDatabase(null))
        .withMessage("value");
  }
}

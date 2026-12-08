package ec.edu.mentora.classroom.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;

/** The database only stores two states, so anything else must be rejected when reading a row. */
@SuppressWarnings("NullAway") // The null case is the behaviour under test.
class EstadoMiembroTest {

  @Test
  void parsesAnActiveMember() {
    assertThat(EstadoMiembro.fromDatabase("ACTIVO")).isEqualTo(EstadoMiembro.ACTIVO);
  }

  @Test
  void parsesAWithdrawnMember() {
    assertThat(EstadoMiembro.fromDatabase("RETIRADO")).isEqualTo(EstadoMiembro.RETIRADO);
  }

  @Test
  void rejectsAValueOutsideTheSchema() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> EstadoMiembro.fromDatabase("SUSPENDIDO"))
        .withMessageContaining("SUSPENDIDO");
  }

  @Test
  void rejectsANullValue() {
    assertThatNullPointerException()
        .isThrownBy(() -> EstadoMiembro.fromDatabase(null))
        .withMessage("value");
  }
}

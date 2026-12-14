package ec.edu.mentora.aca.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CodigoInstitucionalTest {
  @Test
  void aplicaLimiteDeCaracteresDespuesDeNormalizar() {
    assertThat(new CodigoInstitucional("A".repeat(64)).valor()).hasSize(64);
    assertThatThrownBy(() -> new CodigoInstitucional("A".repeat(65)))
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }

  @Test
  void normalizaCodigoInstitucional() {
    assertThat(new CodigoInstitucional("  bgu-01 ").valor()).isEqualTo("BGU-01");
  }

  @Test
  void rechazaCodigoInstitucionalVacio() {
    assertThatThrownBy(() -> new CodigoInstitucional("  "))
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }
}

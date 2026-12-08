package ec.edu.mentora.aca.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CodigoInstitucionalTest {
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

package ec.edu.mentora.aca.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CupoAcademicoTest {
  @Test
  void administraDisponiblesOcupacionYLiberacionSinMutarElOriginal() {
    CupoAcademico cupo = new CupoAcademico(2, 1);

    assertThat(cupo.disponibles()).isEqualTo(1);
    assertThat(cupo.ocupar()).isEqualTo(new CupoAcademico(2, 2));
    assertThat(cupo.liberar()).isEqualTo(new CupoAcademico(2, 0));
    assertThat(cupo).isEqualTo(new CupoAcademico(2, 1));
  }

  @Test
  void rechazaCapacidadNoPositivaOcupacionFueraDeRangoYExcesos() {
    assertThatThrownBy(() -> new CupoAcademico(0, 0)).isInstanceOf(ExcepcionDominioAcademico.class);
    assertThatThrownBy(() -> new CupoAcademico(3, -1))
        .isInstanceOf(ExcepcionDominioAcademico.class);
    assertThatThrownBy(() -> new CupoAcademico(3, 4)).isInstanceOf(ExcepcionDominioAcademico.class);
    assertThatThrownBy(() -> assertThat(new CupoAcademico(1, 1).ocupar()).isNotNull())
        .isInstanceOf(ExcepcionDominioAcademico.class);
    assertThatThrownBy(() -> assertThat(new CupoAcademico(1, 0).liberar()).isNotNull())
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }
}

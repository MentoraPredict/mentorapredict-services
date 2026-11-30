package ec.edu.mentora.aca.domain;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class NivelEducativoTest {
  @Test
  void requiereOrdenPositivo() {
    assertThatThrownBy(
            () ->
                new NivelEducativo(
                    UUID.randomUUID(),
                    new CodigoInstitucional("EGB"),
                    "Educación General Básica",
                    0,
                    EstadoNivelEducativo.ACTIVO))
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }
}

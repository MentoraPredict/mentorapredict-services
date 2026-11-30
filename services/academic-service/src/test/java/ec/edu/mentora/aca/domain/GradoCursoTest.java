package ec.edu.mentora.aca.domain;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class GradoCursoTest {
  @Test
  void requiereIdentificadorDeNivelYOrdenPositivo() {
    assertThatThrownBy(
            () ->
                new GradoCurso(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    new CodigoInstitucional("OCTAVO"),
                    "Octavo",
                    0,
                    EstadoCurso.ACTIVO))
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }
}

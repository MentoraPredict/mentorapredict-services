package ec.edu.mentora.aca.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class NivelEducativoTest {
  @Test
  void nivelActivoPuedeRecibirCursos() {
    NivelEducativo nivel =
        NivelEducativo.activo(UUID.randomUUID(), "EGB", "Educación General Básica", 1);

    assertThat(nivel.puedeRecibirCursos()).isTrue();
  }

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

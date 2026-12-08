package ec.edu.mentora.aca.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class GradoCursoTest {
  @Test
  void activaCursoYPermiteGrupos() {
    GradoCurso curso =
        GradoCurso.activo(
            UUID.randomUUID(),
            UUID.randomUUID(),
            new DatosGradoCurso(
                new CodigoInstitucional("OCTAVO"), "Octavo", 1, EstadoCurso.ACTIVO));

    assertThat(curso.estado()).isEqualTo(EstadoCurso.ACTIVO);
    assertThat(curso.puedeRecibirGrupos()).isTrue();
    assertThat(
            GradoCurso.restaurar(
                    curso.id(),
                    curso.nivelEducativoId(),
                    new DatosGradoCurso(
                        curso.codigo(), curso.nombre(), curso.orden(), EstadoCurso.INACTIVO))
                .puedeRecibirGrupos())
        .isFalse();
  }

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

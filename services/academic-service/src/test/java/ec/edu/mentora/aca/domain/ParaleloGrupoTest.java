package ec.edu.mentora.aca.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ParaleloGrupoTest {
  @Test
  void conservaLasRelacionesDeclaradas() {
    UUID periodoId = UUID.fromString("018f0000-0000-7000-8000-000000000003");
    UUID cursoId = UUID.fromString("018f0000-0000-7000-8000-000000000004");
    ParaleloGrupo grupo =
        new ParaleloGrupo(
            UUID.fromString("018f0000-0000-7000-8000-000000000005"),
            periodoId,
            cursoId,
            new CodigoInstitucional("A"),
            new CupoAcademico(30, 0),
            EstadoGrupo.PLANIFICADO,
            0);

    assertThat(grupo.periodoAcademicoId()).isEqualTo(periodoId);
    assertThat(grupo.gradoCursoId()).isEqualTo(cursoId);
  }

  @Test
  @SuppressWarnings("NullAway")
  void exigeCupoAcademico() {
    assertThatThrownBy(
            () ->
                new ParaleloGrupo(
                    UUID.fromString("018f0000-0000-7000-8000-000000000005"),
                    UUID.fromString("018f0000-0000-7000-8000-000000000003"),
                    UUID.fromString("018f0000-0000-7000-8000-000000000004"),
                    new CodigoInstitucional("A"),
                    null,
                    EstadoGrupo.PLANIFICADO,
                    0))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void actualizarCupoIncrementaLaVersionOptimista() {
    ParaleloGrupo grupo = grupo(new CupoAcademico(30, 12));

    ParaleloGrupo actualizado = grupo.actualizarCupo(20);

    assertThat(actualizado.cupo()).isEqualTo(new CupoAcademico(20, 12));
    assertThat(actualizado.version()).isEqualTo(1);
  }

  @Test
  void rechazaReducirCapacidadPorDebajoDeOcupacion() {
    assertThatThrownBy(
            () -> {
              ParaleloGrupo actualizado = grupo(new CupoAcademico(30, 12)).actualizarCupo(10);
              assertThat(actualizado.cupo().capacidad()).isEqualTo(10);
            })
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }

  private static ParaleloGrupo grupo(CupoAcademico cupo) {
    return new ParaleloGrupo(
        UUID.fromString("018f0000-0000-7000-8000-000000000005"),
        UUID.fromString("018f0000-0000-7000-8000-000000000003"),
        UUID.fromString("018f0000-0000-7000-8000-000000000004"),
        new CodigoInstitucional("A"),
        cupo,
        EstadoGrupo.PLANIFICADO,
        0);
  }
}

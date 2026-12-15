package ec.edu.mentora.aca.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CicloVidaDomainTest {
  @Test
  void periodosSoloCierranActivosYAnulanPlanificados() {
    PeriodoAcademico periodo =
        new PeriodoAcademico(
            UUID.randomUUID(),
            new CodigoInstitucional("P"),
            "Periodo",
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            EstadoPeriodoAcademico.PLANIFICADO,
            3);
    assertThat(periodo.anular().estado()).isEqualTo(EstadoPeriodoAcademico.ANULADO);
    assertThat(periodo.anular().version()).isEqualTo(4);
    assertThat(periodo.activar().cerrar().version()).isEqualTo(5);
    assertThatThrownBy(periodo::cerrar).isInstanceOf(ExcepcionDominioAcademico.class);
    assertThatThrownBy(() -> assertThat(periodo.activar().anular().estado()).isNotNull())
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }

  @Test
  void grupoAbrePlanificadoYCierraSoloPlanificadoSinOcupacion() {
    ParaleloGrupo grupo =
        new ParaleloGrupo(
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            new CodigoInstitucional("A"),
            new CupoAcademico(20, 0),
            EstadoGrupo.PLANIFICADO,
            4);
    assertThat(grupo.abrir().version()).isEqualTo(5);
    assertThat(grupo.cerrarPlanificado().estado()).isEqualTo(EstadoGrupo.CERRADO);
    assertThatThrownBy(() -> assertThat(grupo.abrir().cerrarPlanificado().estado()).isNotNull())
        .isInstanceOf(ExcepcionDominioAcademico.class);
    var ocupado =
        new ParaleloGrupo(
            grupo.id(),
            grupo.periodoAcademicoId(),
            grupo.gradoCursoId(),
            grupo.codigo(),
            new CupoAcademico(20, 1),
            grupo.estado(),
            grupo.version());
    assertThatThrownBy(ocupado::cerrarPlanificado).isInstanceOf(ExcepcionDominioAcademico.class);
    assertThatThrownBy(
            () -> assertThat(grupo.cerrarPlanificado().actualizarCupo(25).cupo()).isNotNull())
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }
}

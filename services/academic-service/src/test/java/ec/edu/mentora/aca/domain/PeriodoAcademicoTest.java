package ec.edu.mentora.aca.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PeriodoAcademicoTest {
  @Test
  void normalizaNombreYPermiteRangoInclusivo() {
    PeriodoAcademico periodo =
        new PeriodoAcademico(
            UUID.fromString("018f0000-0000-7000-8000-000000000001"),
            new CodigoInstitucional("2026-A"),
            "  Año lectivo 2026  ",
            LocalDate.parse("2026-09-01"),
            LocalDate.parse("2026-09-01"),
            EstadoPeriodoAcademico.PLANIFICADO,
            0);

    assertThat(periodo.nombre()).isEqualTo("Año lectivo 2026");
  }

  @Test
  void rechazaVersionNegativa() {
    assertThatThrownBy(
            () ->
                new PeriodoAcademico(
                    UUID.randomUUID(),
                    new CodigoInstitucional("2026"),
                    "Periodo",
                    LocalDate.parse("2026-01-01"),
                    LocalDate.parse("2026-12-31"),
                    EstadoPeriodoAcademico.PLANIFICADO,
                    -1))
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }

  @Test
  void rechazaFinAnteriorAlInicio() {
    assertThatThrownBy(
            () ->
                new PeriodoAcademico(
                    UUID.fromString("018f0000-0000-7000-8000-000000000001"),
                    new CodigoInstitucional("2026-A"),
                    "Periodo 2026",
                    LocalDate.parse("2027-06-30"),
                    LocalDate.parse("2026-09-01"),
                    EstadoPeriodoAcademico.PLANIFICADO,
                    0))
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }

  @Test
  void activaSoloDesdeEstadoPlanificado() {
    PeriodoAcademico periodo = periodo(EstadoPeriodoAcademico.PLANIFICADO);

    assertThat(periodo.activar().estado()).isEqualTo(EstadoPeriodoAcademico.ACTIVO);
    assertThat(periodo.activar().version()).isEqualTo(1);
    assertThatThrownBy(
            () -> {
              PeriodoAcademico activado = periodo(EstadoPeriodoAcademico.ACTIVO).activar();
              assertThat(activado.estado()).isEqualTo(EstadoPeriodoAcademico.ACTIVO);
            })
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }

  @Test
  void actualizaUnPeriodoPlanificadoPeroNoUnoActivo() {
    PeriodoAcademico planificado = periodo(EstadoPeriodoAcademico.PLANIFICADO);
    DatosPeriodoAcademico nuevosDatos =
        new DatosPeriodoAcademico(
            new CodigoInstitucional("2027-A"),
            "Periodo 2027",
            LocalDate.parse("2027-09-01"),
            LocalDate.parse("2028-06-30"));

    assertThat(planificado.actualizar(nuevosDatos).codigo().valor()).isEqualTo("2027-A");
    assertThat(planificado.actualizar(nuevosDatos).version()).isEqualTo(1);
    assertThatThrownBy(
            () -> {
              PeriodoAcademico actualizado =
                  periodo(EstadoPeriodoAcademico.ACTIVO).actualizar(nuevosDatos);
              assertThat(actualizado.estado()).isEqualTo(EstadoPeriodoAcademico.PLANIFICADO);
            })
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }

  private static PeriodoAcademico periodo(EstadoPeriodoAcademico estado) {
    return new PeriodoAcademico(
        UUID.fromString("018f0000-0000-7000-8000-000000000001"),
        new CodigoInstitucional("2026-A"),
        "Periodo 2026",
        LocalDate.parse("2026-09-01"),
        LocalDate.parse("2027-06-30"),
        estado,
        0);
  }
}

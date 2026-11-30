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
            EstadoPeriodoAcademico.PLANIFICADO);

    assertThat(periodo.nombre()).isEqualTo("Año lectivo 2026");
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
                    EstadoPeriodoAcademico.PLANIFICADO))
        .isInstanceOf(ExcepcionDominioAcademico.class);
  }
}

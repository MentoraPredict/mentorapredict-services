package ec.edu.mentora.aca;

import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import java.time.LocalDate;
import java.util.UUID;

/** Academic-period fixture for integration tests. */
final class DatosPeriodo {
  private DatosPeriodo() {}

  static PeriodoAcademico periodo(UUID id) {
    return new PeriodoAcademico(
        id,
        new CodigoInstitucional("2026-A"),
        "Periodo 2026-A",
        LocalDate.parse("2026-09-01"),
        LocalDate.parse("2027-06-30"),
        EstadoPeriodoAcademico.PLANIFICADO,
        0);
  }
}

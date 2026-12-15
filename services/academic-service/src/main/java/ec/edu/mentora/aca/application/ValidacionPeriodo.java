package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import java.util.UUID;

final class ValidacionPeriodo {
  private ValidacionPeriodo() {}

  static PeriodoAcademico planificado(
      PeriodoAcademicoRepositoryPort periodos, UUID id, long versionEsperada) {
    if (versionEsperada < 0) {
      throw new IllegalArgumentException("Expected version cannot be negative");
    }
    PeriodoAcademico periodo =
        periodos
            .buscar(id)
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("academic period"));
    if (periodo.estado() != EstadoPeriodoAcademico.PLANIFICADO) {
      throw new EstadoPeriodoIncompatibleException();
    }
    if (periodo.version() != versionEsperada) {
      throw new VersionPeriodoObsoletaException();
    }
    return periodo;
  }
}

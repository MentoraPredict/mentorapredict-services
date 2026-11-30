package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.domain.PeriodoAcademico;

/** Persistence port for academic periods. */
public interface PeriodoAcademicoRepositoryPort {
  void guardar(PeriodoAcademico periodo);
}

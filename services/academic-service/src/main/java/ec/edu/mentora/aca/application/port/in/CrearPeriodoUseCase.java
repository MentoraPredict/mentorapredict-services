package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.PeriodoAcademico;

public interface CrearPeriodoUseCase {
  PeriodoAcademico crear(CrearPeriodoCommand command);
}

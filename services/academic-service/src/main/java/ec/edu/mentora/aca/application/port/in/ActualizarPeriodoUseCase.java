package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.PeriodoAcademico;

public interface ActualizarPeriodoUseCase {
  PeriodoAcademico actualizar(ActualizarPeriodoCommand command);
}

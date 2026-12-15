package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.PeriodoAcademico;
import java.util.UUID;

public interface ActivarPeriodoUseCase {
  PeriodoAcademico activar(UUID id, long versionEsperada);
}

package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.GradoCurso;
import java.util.UUID;

/** Internal validation port used when creating academic groups. */
public interface ConsultarCursoActivoUseCase {
  GradoCurso obtenerActivo(UUID id);
}

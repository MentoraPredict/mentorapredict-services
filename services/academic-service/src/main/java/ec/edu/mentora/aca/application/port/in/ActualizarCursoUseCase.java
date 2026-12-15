package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.GradoCurso;

public interface ActualizarCursoUseCase {
  GradoCurso actualizar(ActualizarCursoCommand command);
}

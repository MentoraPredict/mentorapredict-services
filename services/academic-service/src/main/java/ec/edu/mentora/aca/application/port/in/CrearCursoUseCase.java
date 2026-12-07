package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.GradoCurso;

public interface CrearCursoUseCase {
  GradoCurso crear(CrearCursoCommand command);
}

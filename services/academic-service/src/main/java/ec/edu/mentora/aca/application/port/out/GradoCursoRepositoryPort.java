package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.domain.GradoCurso;

/** Persistence port for grades and courses. */
public interface GradoCursoRepositoryPort {
  void guardar(GradoCurso curso);
}

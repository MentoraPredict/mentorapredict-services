package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.domain.GradoCurso;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for grades and courses. */
public interface GradoCursoRepositoryPort {
  void guardar(GradoCurso curso);

  Optional<GradoCurso> buscar(UUID id);

  List<GradoCurso> listarPorNivel(UUID nivelEducativoId);

  List<GradoCurso> listar();

  int actualizar(GradoCurso curso);
}

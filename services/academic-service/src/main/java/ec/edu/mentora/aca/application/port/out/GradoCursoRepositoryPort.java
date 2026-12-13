package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.aca.domain.GradoCurso;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for grades and courses. */
public interface GradoCursoRepositoryPort {
  void guardar(GradoCurso curso);

  Optional<GradoCurso> buscar(UUID id);

  /** Requires a transaction; holds a shared row lock until it completes. */
  Optional<GradoCurso> buscarParaValidar(UUID id);

  Optional<GradoCurso> buscarParaActualizar(UUID id);

  boolean existeActivoEnNivel(UUID nivelId);

  List<GradoCurso> listarPorNivel(UUID nivelEducativoId);

  List<GradoCurso> listar();

  List<GradoCurso> pagina(SolicitudPagina solicitud);

  List<GradoCurso> paginaPorNivel(UUID nivelId, SolicitudPagina solicitud);

  int actualizar(GradoCurso curso);
}

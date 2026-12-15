package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.aca.domain.EstadoGrupo;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for groups/parallels. */
public interface ParaleloGrupoRepositoryPort {
  void guardar(ParaleloGrupo grupo);

  Optional<ParaleloGrupo> buscar(UUID id);

  Optional<ParaleloGrupo> buscarParaActualizar(UUID id);

  List<ParaleloGrupo> listarPorPeriodo(UUID periodoId);

  List<ParaleloGrupo> listar();

  List<ParaleloGrupo> pagina(SolicitudPagina solicitud);

  List<ParaleloGrupo> paginaPorPeriodo(UUID periodoId, SolicitudPagina solicitud);

  boolean existeOperativoEnPeriodoVigente(UUID cursoId);

  boolean existeOperativoEnPeriodo(UUID periodoId);

  int cambiarEstado(
      UUID id, EstadoGrupo estadoAnterior, EstadoGrupo estadoNuevo, long versionEsperada);

  int actualizarCupo(UUID id, int capacidad, long versionEsperada);
}

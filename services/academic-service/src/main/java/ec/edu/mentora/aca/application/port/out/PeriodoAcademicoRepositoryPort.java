package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for academic periods. */
public interface PeriodoAcademicoRepositoryPort {
  void guardar(PeriodoAcademico periodo);

  Optional<PeriodoAcademico> buscar(UUID id);

  /** Requires a transaction; holds a shared row lock until it completes. */
  Optional<PeriodoAcademico> buscarParaValidar(UUID id);

  Optional<PeriodoAcademico> buscarParaActualizar(UUID id);

  List<PeriodoAcademico> listar();

  List<PeriodoAcademico> pagina(SolicitudPagina solicitud);

  int actualizarSiPlanificado(PeriodoAcademico periodo, long versionEsperada);

  int activarSiPlanificado(UUID id, long versionEsperada);

  int cambiarEstado(
      UUID id,
      EstadoPeriodoAcademico estadoAnterior,
      EstadoPeriodoAcademico estadoNuevo,
      long versionEsperada);
}

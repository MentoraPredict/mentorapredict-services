package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;

final class FinalizarPeriodo {
  private final PeriodoAcademicoRepositoryPort periodos;
  private final ParaleloGrupoRepositoryPort grupos;

  FinalizarPeriodo(PeriodoAcademicoRepositoryPort periodos, ParaleloGrupoRepositoryPort grupos) {
    this.periodos = periodos;
    this.grupos = grupos;
  }

  PeriodoAcademico ejecutar(UUID id, long version, EstadoPeriodoAcademico estado) {
    TenantContext.require();
    if (version < 0) {
      throw new IllegalArgumentException("Expected version cannot be negative");
    }
    PeriodoAcademico actual =
        periodos
            .buscarParaActualizar(id)
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("academic period"));
    EstadoPeriodoAcademico requerido =
        estado == EstadoPeriodoAcademico.CERRADO
            ? EstadoPeriodoAcademico.ACTIVO
            : EstadoPeriodoAcademico.PLANIFICADO;
    if (actual.estado() != requerido) {
      throw new EstadoPeriodoIncompatibleException();
    }
    if (actual.version() != version) {
      throw new VersionPeriodoObsoletaException();
    }
    if (grupos.existeOperativoEnPeriodo(id)) {
      throw new DependenciasActivasException("The period has operational groups");
    }
    PeriodoAcademico resultado =
        estado == EstadoPeriodoAcademico.CERRADO ? actual.cerrar() : actual.anular();
    if (periodos.cambiarEstado(id, requerido, estado, version) != 1) {
      throw new VersionPeriodoObsoletaException();
    }
    return resultado;
  }
}

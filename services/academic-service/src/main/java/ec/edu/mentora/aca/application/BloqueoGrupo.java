package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ConsultarCursoActivoUseCase;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;

final class BloqueoGrupo {
  private final PeriodoAcademicoRepositoryPort periodos;
  private final ParaleloGrupoRepositoryPort grupos;

  BloqueoGrupo(PeriodoAcademicoRepositoryPort periodos, ParaleloGrupoRepositoryPort grupos) {
    this.periodos = periodos;
    this.grupos = grupos;
  }

  ParaleloGrupo bloquear(UUID id, long version, Optional<ConsultarCursoActivoUseCase> cursos) {
    TenantContext.require();
    if (version < 0) {
      throw new IllegalArgumentException("Expected version cannot be negative");
    }
    ParaleloGrupo inicial =
        grupos
            .buscar(id)
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("parallel or group"));
    PeriodoAcademico periodo =
        periodos
            .buscarParaValidar(inicial.periodoAcademicoId())
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("academic period"));
    if (!periodo.permiteGestionDeGrupos()
        || (cursos.isPresent() && periodo.estado() != EstadoPeriodoAcademico.ACTIVO)) {
      throw new EstadoPeriodoIncompatibleException();
    }
    cursos.ifPresent(servicio -> servicio.obtenerActivo(inicial.gradoCursoId()));
    ParaleloGrupo grupo =
        grupos
            .buscarParaActualizar(id)
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("parallel or group"));
    if (!grupo.periodoAcademicoId().equals(inicial.periodoAcademicoId())
        || !grupo.gradoCursoId().equals(inicial.gradoCursoId())
        || grupo.version() != version) {
      throw new VersionGrupoObsoletaException();
    }
    return grupo;
  }
}

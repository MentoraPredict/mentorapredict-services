package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.out.EventosAcademicosPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class ActivarPeriodoService implements ActivarPeriodoUseCase {
  private final PeriodoAcademicoRepositoryPort periodos;
  private final EventosAcademicosPort eventos;

  public ActivarPeriodoService(
      PeriodoAcademicoRepositoryPort periodos, EventosAcademicosPort eventos) {
    this.periodos = periodos;
    this.eventos = eventos;
  }

  @Override
  @Transactional
  public PeriodoAcademico activar(UUID id, long versionEsperada) {
    TenantContext.require();
    PeriodoAcademico existente = ValidacionPeriodo.planificado(periodos, id, versionEsperada);
    if (periodos.listar().stream()
        .anyMatch(
            periodo ->
                !periodo.id().equals(id) && periodo.estado() == EstadoPeriodoAcademico.ACTIVO)) {
      throw new EstadoAcademicoIncompatibleException(
          "This institution already has an active period");
    }
    PeriodoAcademico activo = existente.activar();
    if (periodos.activarSiPlanificado(activo.id(), versionEsperada) != 1) {
      ValidacionPeriodo.planificado(periodos, id, versionEsperada);
      throw new VersionPeriodoObsoletaException();
    }
    PeriodoAcademico persistido =
        periodos
            .buscar(activo.id())
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("academic period"));
    eventos.periodoActivado(persistido);
    return persistido;
  }
}

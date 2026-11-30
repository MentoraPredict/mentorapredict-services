package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ActualizarPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.platform.tenant.TenantContext;

public class ActualizarPeriodoService implements ActualizarPeriodoUseCase {
  private final PeriodoAcademicoRepositoryPort periodos;

  public ActualizarPeriodoService(PeriodoAcademicoRepositoryPort periodos) {
    this.periodos = periodos;
  }

  @Override
  public PeriodoAcademico actualizar(ActualizarPeriodoCommand command) {
    TenantContext.require();
    PeriodoAcademico existente =
        periodos
            .buscar(command.id())
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("academic period"));
    PeriodoAcademico actualizado = existente.actualizar(command.datosDominio());
    if (periodos.actualizarSiPlanificado(actualizado) != 1) {
      throw new ConflictoAcademicoException("The academic period changed concurrently");
    }
    return actualizado;
  }
}

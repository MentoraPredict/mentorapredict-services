package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.CrearPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoUseCase;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.tenant.TenantContext;

public class CrearPeriodoService implements CrearPeriodoUseCase {
  private final PeriodoAcademicoRepositoryPort periodos;
  private final IdGenerator ids;

  public CrearPeriodoService(PeriodoAcademicoRepositoryPort periodos, IdGenerator ids) {
    this.periodos = periodos;
    this.ids = ids;
  }

  @Override
  public PeriodoAcademico crear(CrearPeriodoCommand command) {
    TenantContext.require();
    PeriodoAcademico periodo = PeriodoAcademico.planificado(ids.newId(), command.datosDominio());
    periodos.guardar(periodo);
    return periodo;
  }
}

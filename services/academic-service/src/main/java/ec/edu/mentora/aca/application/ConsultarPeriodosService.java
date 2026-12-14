package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ConsultarPeriodosUseCase;
import ec.edu.mentora.aca.application.port.in.PaginaAcademica;
import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.UUID;

public class ConsultarPeriodosService implements ConsultarPeriodosUseCase {
  private final PeriodoAcademicoRepositoryPort periodos;

  public ConsultarPeriodosService(PeriodoAcademicoRepositoryPort periodos) {
    this.periodos = periodos;
  }

  @Override
  public PeriodoAcademico consultar(UUID id) {
    TenantContext.require();
    return periodos
        .buscar(id)
        .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("academic period"));
  }

  @Override
  public List<PeriodoAcademico> listar() {
    TenantContext.require();
    return periodos.listar();
  }

  @Override
  public PaginaAcademica<PeriodoAcademico> pagina(SolicitudPagina solicitud) {
    TenantContext.require();
    return PaginasAcademicas.crear(periodos.pagina(solicitud), solicitud, PeriodoAcademico::id);
  }
}

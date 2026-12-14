package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ConsultarGruposUseCase;
import ec.edu.mentora.aca.application.port.in.PaginaAcademica;
import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.UUID;

public class ConsultarGruposService implements ConsultarGruposUseCase {
  private final ParaleloGrupoRepositoryPort grupos;
  private final PeriodoAcademicoRepositoryPort periodos;

  public ConsultarGruposService(
      ParaleloGrupoRepositoryPort grupos, PeriodoAcademicoRepositoryPort periodos) {
    this.grupos = grupos;
    this.periodos = periodos;
  }

  @Override
  public ParaleloGrupo consultar(UUID id) {
    TenantContext.require();
    return grupos
        .buscar(id)
        .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("parallel or group"));
  }

  @Override
  public List<ParaleloGrupo> listar(UUID periodoId) {
    TenantContext.require();
    if (periodos.buscar(periodoId).isEmpty()) {
      throw new RecursoAcademicoNoEncontradoException("academic period");
    }
    return grupos.listarPorPeriodo(periodoId);
  }

  @Override
  public List<ParaleloGrupo> listarTodos() {
    TenantContext.require();
    return grupos.listar();
  }

  @Override
  public PaginaAcademica<ParaleloGrupo> pagina(SolicitudPagina solicitud) {
    TenantContext.require();
    return PaginasAcademicas.crear(grupos.pagina(solicitud), solicitud, ParaleloGrupo::id);
  }

  @Override
  public PaginaAcademica<ParaleloGrupo> paginaPorPeriodo(
      UUID periodoId, SolicitudPagina solicitud) {
    TenantContext.require();
    if (periodos.buscar(periodoId).isEmpty()) {
      throw new RecursoAcademicoNoEncontradoException("academic period");
    }
    return PaginasAcademicas.crear(
        grupos.paginaPorPeriodo(periodoId, solicitud), solicitud, ParaleloGrupo::id);
  }
}

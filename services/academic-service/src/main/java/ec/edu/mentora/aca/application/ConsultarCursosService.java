package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ConsultarCursosUseCase;
import ec.edu.mentora.aca.application.port.in.PaginaAcademica;
import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.domain.GradoCurso;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.UUID;

public class ConsultarCursosService implements ConsultarCursosUseCase {
  private final GradoCursoRepositoryPort cursos;
  private final NivelEducativoRepositoryPort niveles;

  public ConsultarCursosService(
      GradoCursoRepositoryPort cursos, NivelEducativoRepositoryPort niveles) {
    this.cursos = cursos;
    this.niveles = niveles;
  }

  @Override
  public GradoCurso consultar(UUID id) {
    TenantContext.require();
    return cursos
        .buscar(id)
        .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("grade or course"));
  }

  @Override
  public List<GradoCurso> listar(UUID nivelEducativoId) {
    TenantContext.require();
    if (niveles.buscar(nivelEducativoId).isEmpty()) {
      throw new RecursoAcademicoNoEncontradoException("education level");
    }
    return cursos.listarPorNivel(nivelEducativoId);
  }

  @Override
  public List<GradoCurso> listarTodos() {
    TenantContext.require();
    return cursos.listar();
  }

  @Override
  public PaginaAcademica<GradoCurso> pagina(SolicitudPagina solicitud) {
    TenantContext.require();
    return PaginasAcademicas.crear(cursos.pagina(solicitud), solicitud, GradoCurso::id);
  }

  @Override
  public PaginaAcademica<GradoCurso> paginaPorNivel(UUID nivelId, SolicitudPagina solicitud) {
    TenantContext.require();
    if (niveles.buscar(nivelId).isEmpty()) {
      throw new RecursoAcademicoNoEncontradoException("education level");
    }
    return PaginasAcademicas.crear(
        cursos.paginaPorNivel(nivelId, solicitud), solicitud, GradoCurso::id);
  }
}

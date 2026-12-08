package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ActualizarCursoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.domain.GradoCurso;
import ec.edu.mentora.platform.tenant.TenantContext;

public class ActualizarCursoService implements ActualizarCursoUseCase {
  private final GradoCursoRepositoryPort cursos;
  private final NivelEducativoRepositoryPort niveles;

  public ActualizarCursoService(
      GradoCursoRepositoryPort cursos, NivelEducativoRepositoryPort niveles) {
    this.cursos = cursos;
    this.niveles = niveles;
  }

  @Override
  public GradoCurso actualizar(ActualizarCursoCommand command) {
    TenantContext.require();
    if (cursos.buscar(command.id()).isEmpty()) {
      throw new RecursoAcademicoNoEncontradoException("grade or course");
    }
    var nivel =
        niveles
            .buscar(command.nivelEducativoId())
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("education level"));
    if (!nivel.puedeRecibirCursos() && command.requiereNivelActivo()) {
      throw new ConflictoAcademicoException("An active course requires an active education level");
    }
    GradoCurso curso = GradoCurso.restaurar(command.id(), nivel.id(), command.datosDominio());
    if (cursos.actualizar(curso) != 1) {
      throw new RecursoAcademicoNoEncontradoException("grade or course");
    }
    return curso;
  }
}

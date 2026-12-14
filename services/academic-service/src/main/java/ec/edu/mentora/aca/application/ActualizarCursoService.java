package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ActualizarCursoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoCurso;
import ec.edu.mentora.aca.domain.GradoCurso;
import ec.edu.mentora.platform.tenant.TenantContext;
import org.springframework.transaction.annotation.Transactional;

public class ActualizarCursoService implements ActualizarCursoUseCase {
  private final GradoCursoRepositoryPort cursos;
  private final NivelEducativoRepositoryPort niveles;
  private final ParaleloGrupoRepositoryPort grupos;

  public ActualizarCursoService(
      GradoCursoRepositoryPort cursos,
      NivelEducativoRepositoryPort niveles,
      ParaleloGrupoRepositoryPort grupos) {
    this.cursos = cursos;
    this.niveles = niveles;
    this.grupos = grupos;
  }

  @Override
  @Transactional
  public GradoCurso actualizar(ActualizarCursoCommand command) {
    TenantContext.require();
    if (cursos.buscar(command.id()).isEmpty()) {
      throw new RecursoAcademicoNoEncontradoException("grade or course");
    }
    var nivel =
        niveles
            .buscarParaValidar(command.nivelEducativoId())
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("education level"));
    if (!nivel.puedeRecibirCursos() && command.requiereNivelActivo()) {
      throw new EstadoAcademicoIncompatibleException(
          "An active course requires an active education level");
    }
    GradoCurso existente =
        cursos
            .buscarParaActualizar(command.id())
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("grade or course"));
    if (command.estado() == EstadoCurso.INACTIVO
        && existente.estado() == EstadoCurso.ACTIVO
        && grupos.existeOperativoEnPeriodoVigente(command.id())) {
      throw new DependenciasActivasException(
          "A course with operational groups cannot be deactivated");
    }
    GradoCurso curso = GradoCurso.restaurar(command.id(), nivel.id(), command.datosDominio());
    if (cursos.actualizar(curso) != 1) {
      throw new RecursoAcademicoNoEncontradoException("grade or course");
    }
    return curso;
  }
}

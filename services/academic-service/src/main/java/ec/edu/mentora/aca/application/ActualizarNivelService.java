package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ActualizarNivelCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoNivelEducativo;
import ec.edu.mentora.aca.domain.NivelEducativo;
import ec.edu.mentora.platform.tenant.TenantContext;
import org.springframework.transaction.annotation.Transactional;

public class ActualizarNivelService implements ActualizarNivelUseCase {
  private final NivelEducativoRepositoryPort niveles;
  private final GradoCursoRepositoryPort cursos;

  public ActualizarNivelService(
      NivelEducativoRepositoryPort niveles, GradoCursoRepositoryPort cursos) {
    this.niveles = niveles;
    this.cursos = cursos;
  }

  @Override
  @Transactional
  public NivelEducativo actualizar(ActualizarNivelCommand command) {
    TenantContext.require();
    NivelEducativo existente =
        niveles
            .buscarParaActualizar(command.id())
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("education level"));
    if (command.estado() == EstadoNivelEducativo.INACTIVO
        && existente.estado() == EstadoNivelEducativo.ACTIVO
        && cursos.existeActivoEnNivel(command.id())) {
      throw new DependenciasActivasException(
          "An education level with active courses cannot be deactivated");
    }
    NivelEducativo nivel =
        new NivelEducativo(
            command.id(),
            new ec.edu.mentora.aca.domain.CodigoInstitucional(command.codigo()),
            command.nombre(),
            command.orden(),
            command.estado());
    if (niveles.actualizar(nivel) != 1) {
      throw new RecursoAcademicoNoEncontradoException("education level");
    }
    return nivel;
  }
}

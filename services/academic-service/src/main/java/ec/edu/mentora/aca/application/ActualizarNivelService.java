package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ActualizarNivelCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelUseCase;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.domain.NivelEducativo;
import ec.edu.mentora.platform.tenant.TenantContext;

public class ActualizarNivelService implements ActualizarNivelUseCase {
  private final NivelEducativoRepositoryPort niveles;

  public ActualizarNivelService(NivelEducativoRepositoryPort niveles) {
    this.niveles = niveles;
  }

  @Override
  public NivelEducativo actualizar(ActualizarNivelCommand command) {
    TenantContext.require();
    if (niveles.buscar(command.id()).isEmpty()) {
      throw new RecursoAcademicoNoEncontradoException("education level");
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

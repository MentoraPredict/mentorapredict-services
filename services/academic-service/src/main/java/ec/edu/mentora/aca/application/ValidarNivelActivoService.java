package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ValidarNivelActivoUseCase;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;

public class ValidarNivelActivoService implements ValidarNivelActivoUseCase {
  private final NivelEducativoRepositoryPort niveles;

  public ValidarNivelActivoService(NivelEducativoRepositoryPort niveles) {
    this.niveles = niveles;
  }

  @Override
  public void validar(UUID nivelId) {
    TenantContext.require();
    var nivel =
        niveles
            .buscar(nivelId)
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("education level"));
    if (!nivel.puedeRecibirCursos()) {
      throw new ConflictoAcademicoException("An inactive education level cannot receive courses");
    }
  }
}

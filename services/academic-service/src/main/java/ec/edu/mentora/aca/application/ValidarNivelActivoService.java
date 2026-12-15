package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ValidarNivelActivoUseCase;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class ValidarNivelActivoService implements ValidarNivelActivoUseCase {
  private final NivelEducativoRepositoryPort niveles;

  public ValidarNivelActivoService(NivelEducativoRepositoryPort niveles) {
    this.niveles = niveles;
  }

  @Override
  @Transactional
  public void validar(UUID nivelId) {
    TenantContext.require();
    var nivel =
        niveles
            .buscarParaValidar(nivelId)
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("education level"));
    if (!nivel.puedeRecibirCursos()) {
      throw new EstadoAcademicoIncompatibleException(
          "An inactive education level cannot receive courses");
    }
  }
}

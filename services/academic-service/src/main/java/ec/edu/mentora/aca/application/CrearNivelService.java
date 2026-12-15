package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.CrearNivelCommand;
import ec.edu.mentora.aca.application.port.in.CrearNivelUseCase;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.domain.NivelEducativo;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.tenant.TenantContext;

public class CrearNivelService implements CrearNivelUseCase {
  private final NivelEducativoRepositoryPort niveles;
  private final IdGenerator ids;

  public CrearNivelService(NivelEducativoRepositoryPort niveles, IdGenerator ids) {
    this.niveles = niveles;
    this.ids = ids;
  }

  @Override
  public NivelEducativo crear(CrearNivelCommand command) {
    TenantContext.require();
    NivelEducativo nivel =
        NivelEducativo.activo(ids.newId(), command.codigo(), command.nombre(), command.orden());
    niveles.guardar(nivel);
    return nivel;
  }
}

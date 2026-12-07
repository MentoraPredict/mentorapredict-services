package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.AsociarRepresentanteUseCase;
import ec.edu.mentora.peo.application.port.in.ConsultarVinculosUseCase;
import ec.edu.mentora.peo.application.port.in.VinculosUseCase;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.List;
import java.util.UUID;

@org.springframework.stereotype.Service
public final class VinculosService implements VinculosUseCase {
  private final AsociarRepresentanteUseCase asociar;
  private final ConsultarVinculosUseCase consultar;

  public VinculosService(AsociarRepresentanteUseCase asociar, ConsultarVinculosUseCase consultar) {
    this.asociar = asociar;
    this.consultar = consultar;
  }

  @Override
  public VinculoEstudianteRepresentante asociar(
      UUID estudianteId,
      UUID representanteId,
      VinculoEstudianteRepresentante.TipoVinculo tipo,
      boolean principal) {
    return asociar.asociar(estudianteId, representanteId, tipo, principal);
  }

  @Override
  public List<VinculoEstudianteRepresentante> consultar(UUID estudianteId) {
    return consultar.consultar(estudianteId);
  }
}

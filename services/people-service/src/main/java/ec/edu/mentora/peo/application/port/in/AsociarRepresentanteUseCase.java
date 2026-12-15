package ec.edu.mentora.peo.application.port.in;

import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.UUID;

public interface AsociarRepresentanteUseCase {
  VinculoEstudianteRepresentante asociar(
      UUID estudianteId,
      UUID representanteId,
      VinculoEstudianteRepresentante.TipoVinculo tipo,
      boolean principal);
}

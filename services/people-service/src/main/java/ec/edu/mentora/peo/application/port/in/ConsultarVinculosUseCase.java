package ec.edu.mentora.peo.application.port.in;

import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.List;
import java.util.UUID;

public interface ConsultarVinculosUseCase {
  List<VinculoEstudianteRepresentante> consultar(UUID estudianteId);
}

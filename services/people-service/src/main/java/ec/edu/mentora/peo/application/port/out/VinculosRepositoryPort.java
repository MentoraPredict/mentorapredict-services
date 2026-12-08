package ec.edu.mentora.peo.application.port.out;

import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.List;
import java.util.UUID;

public interface VinculosRepositoryPort {
  void guardar(VinculoEstudianteRepresentante vinculo);

  List<VinculoEstudianteRepresentante> porEstudiante(UUID estudianteId);
}

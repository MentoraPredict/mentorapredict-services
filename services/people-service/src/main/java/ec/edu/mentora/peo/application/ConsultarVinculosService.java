package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.ConsultarVinculosUseCase;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.application.port.out.VinculosRepositoryPort;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.List;
import java.util.UUID;

@org.springframework.stereotype.Service
public final class ConsultarVinculosService implements ConsultarVinculosUseCase {
  private final PersonaQueriesPort personas;
  private final VinculosRepositoryPort vinculos;

  public ConsultarVinculosService(PersonaQueriesPort personas, VinculosRepositoryPort vinculos) {
    this.personas = personas;
    this.vinculos = vinculos;
  }

  @Override
  public List<VinculoEstudianteRepresentante> consultar(UUID estudianteId) {
    boolean esEstudiante =
        personas
            .buscar(estudianteId)
            .map(persona -> persona.roles().contains("ESTUDIANTE"))
            .orElse(false);
    if (!esEstudiante) {
      throw new PersonaNoEncontradaException(estudianteId);
    }
    return vinculos.porEstudiante(estudianteId);
  }
}

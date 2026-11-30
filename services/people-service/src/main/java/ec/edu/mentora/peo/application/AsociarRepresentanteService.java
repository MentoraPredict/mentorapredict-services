package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.AsociarRepresentanteUseCase;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.application.port.out.VinculosRepositoryPort;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.UUID;

@org.springframework.stereotype.Service
public final class AsociarRepresentanteService implements AsociarRepresentanteUseCase {
  private final PersonaQueriesPort personas;
  private final VinculosRepositoryPort vinculos;

  public AsociarRepresentanteService(PersonaQueriesPort personas, VinculosRepositoryPort vinculos) {
    this.personas = personas;
    this.vinculos = vinculos;
  }

  @Override
  public VinculoEstudianteRepresentante asociar(
      UUID estudianteId,
      UUID representanteId,
      VinculoEstudianteRepresentante.TipoVinculo tipo,
      boolean principal) {
    if (!tieneRol(estudianteId, "ESTUDIANTE")) {
      throw new PersonaNoEncontradaException(estudianteId);
    }
    if (!tieneRol(representanteId, "REPRESENTANTE")) {
      throw new PersonaNoEncontradaException(representanteId);
    }
    VinculoEstudianteRepresentante vinculo =
        new VinculoEstudianteRepresentante(estudianteId, representanteId, tipo, principal);
    vinculos.guardar(vinculo);
    return vinculo;
  }

  private boolean tieneRol(UUID personaId, String rol) {
    return personas.buscar(personaId).map(persona -> persona.roles().contains(rol)).orElse(false);
  }
}

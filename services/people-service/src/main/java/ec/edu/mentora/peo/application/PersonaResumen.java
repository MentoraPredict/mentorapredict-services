package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.domain.EstadoPersona;
import java.util.Set;
import java.util.UUID;

public record PersonaResumen(UUID id, EstadoPersona estado, Set<String> roles) {
  public PersonaResumen {
    roles = Set.copyOf(roles);
  }
}

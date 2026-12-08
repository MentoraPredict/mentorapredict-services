package ec.edu.mentora.peo.domain;

import java.util.Objects;
import java.util.UUID;

public record PerfilRepresentante(UUID personaId, EstadoPerfil estado) {
  public PerfilRepresentante {
    Objects.requireNonNull(personaId, "person id is required");
    Objects.requireNonNull(estado, "state is required");
  }

  public static PerfilRepresentante registrar(UUID personaId) {
    return new PerfilRepresentante(personaId, EstadoPerfil.ACTIVO);
  }
}

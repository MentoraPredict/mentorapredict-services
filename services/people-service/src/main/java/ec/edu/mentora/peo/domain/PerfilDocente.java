package ec.edu.mentora.peo.domain;

import java.util.Objects;
import java.util.UUID;

public record PerfilDocente(UUID personaId, String codigoInstitucional, EstadoPerfil estado) {
  public PerfilDocente {
    Objects.requireNonNull(personaId, "person id is required");
    if (codigoInstitucional == null || codigoInstitucional.isBlank()) {
      throw new IllegalArgumentException("institutional code is required");
    }
    codigoInstitucional = codigoInstitucional.strip();
    Objects.requireNonNull(estado, "state is required");
  }

  public static PerfilDocente registrar(UUID personaId, String codigoInstitucional) {
    return new PerfilDocente(personaId, codigoInstitucional, EstadoPerfil.ACTIVO);
  }
}

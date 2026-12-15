package ec.edu.mentora.peo.domain;

import java.util.Objects;
import java.util.UUID;

public record VinculoEstudianteRepresentante(
    UUID estudianteId, UUID representanteId, TipoVinculo tipo, boolean principal) {
  public VinculoEstudianteRepresentante {
    Objects.requireNonNull(estudianteId, "student id is required");
    Objects.requireNonNull(representanteId, "guardian id is required");
    Objects.requireNonNull(tipo, "relationship type is required");
    if (estudianteId.equals(representanteId)) {
      throw new IllegalArgumentException("A person cannot represent themselves as their student");
    }
  }

  public enum TipoVinculo {
    MADRE,
    PADRE,
    TUTOR_LEGAL,
    OTRO
  }
}

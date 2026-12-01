package ec.edu.mentora.peo.domain;

import java.util.Objects;
import java.util.UUID;

public record PerfilEstudiante(UUID personaId, String codigoInstitucional, EstadoPerfil estado) {
  public PerfilEstudiante {
    Objects.requireNonNull(personaId, "person id is required");
    codigoInstitucional = requerido(codigoInstitucional, "institutional code");
    Objects.requireNonNull(estado, "state is required");
  }

  public static PerfilEstudiante registrar(UUID personaId, String codigoInstitucional) {
    return new PerfilEstudiante(personaId, codigoInstitucional, EstadoPerfil.ACTIVO);
  }

  private static String requerido(String valor, String campo) {
    if (valor == null || valor.isBlank()) {
      throw new IllegalArgumentException(campo + " is required");
    }
    return valor.strip();
  }
}

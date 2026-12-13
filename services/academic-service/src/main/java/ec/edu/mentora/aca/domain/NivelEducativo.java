package ec.edu.mentora.aca.domain;

import java.util.Objects;
import java.util.UUID;

/** Ordered education-level catalog item. */
public record NivelEducativo(
    UUID id, CodigoInstitucional codigo, String nombre, int orden, EstadoNivelEducativo estado) {
  public static NivelEducativo activo(UUID id, String codigo, String nombre, int orden) {
    return new NivelEducativo(
        id, new CodigoInstitucional(codigo), nombre, orden, EstadoNivelEducativo.ACTIVO);
  }

  public boolean puedeRecibirCursos() {
    return estado == EstadoNivelEducativo.ACTIVO;
  }

  public NivelEducativo {
    Objects.requireNonNull(id, "Education level id is required");
    Objects.requireNonNull(codigo, "Education level code is required");
    Objects.requireNonNull(nombre, "Education level name is required");
    nombre = nombre.strip();
    if (nombre.isBlank()) {
      throw new ExcepcionDominioAcademico("Education level name is required");
    }
    if (nombre.codePointCount(0, nombre.length()) > 160) {
      throw new ExcepcionDominioAcademico("Education level name exceeds 160 characters");
    }
    if (orden < 1) {
      throw new ExcepcionDominioAcademico("Education level order must be positive");
    }
    Objects.requireNonNull(estado, "Education level state is required");
  }
}

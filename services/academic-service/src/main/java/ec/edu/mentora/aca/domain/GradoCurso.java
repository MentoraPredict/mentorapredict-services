package ec.edu.mentora.aca.domain;

import java.util.Objects;
import java.util.UUID;

/** Grade/course belonging to an education level. */
public record GradoCurso(
    UUID id,
    UUID nivelEducativoId,
    CodigoInstitucional codigo,
    String nombre,
    int orden,
    EstadoCurso estado) {
  public static GradoCurso activo(UUID id, UUID nivelEducativoId, DatosGradoCurso datos) {
    return new GradoCurso(
        id, nivelEducativoId, datos.codigo(), datos.nombre(), datos.orden(), EstadoCurso.ACTIVO);
  }

  public static GradoCurso restaurar(UUID id, UUID nivelEducativoId, DatosGradoCurso datos) {
    return new GradoCurso(
        id, nivelEducativoId, datos.codigo(), datos.nombre(), datos.orden(), datos.estado());
  }

  public GradoCurso {
    Objects.requireNonNull(id, "Grade/course id is required");
    Objects.requireNonNull(nivelEducativoId, "Education level id is required");
    Objects.requireNonNull(codigo, "Grade/course code is required");
    Objects.requireNonNull(nombre, "Grade/course name is required");
    nombre = nombre.strip();
    if (nombre.isBlank()) {
      throw new ExcepcionDominioAcademico("Grade/course name is required");
    }
    if (nombre.codePointCount(0, nombre.length()) > 160) {
      throw new ExcepcionDominioAcademico("Grade/course name exceeds 160 characters");
    }
    if (orden < 1) {
      throw new ExcepcionDominioAcademico("Grade/course order must be positive");
    }
    Objects.requireNonNull(estado, "Grade/course state is required");
  }

  public boolean puedeRecibirGrupos() {
    return estado == EstadoCurso.ACTIVO;
  }
}

package ec.edu.mentora.classroom.application.proyeccion;

import java.util.Objects;
import java.util.UUID;

/** Classroom to create or update from a published teaching distribution. */
public record AulaDistribuida(
    UUID id,
    int anioLectivo,
    UUID paraleloId,
    UUID asignaturaId,
    UUID docenteId,
    String nombre,
    String codigo) {

  public AulaDistribuida {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(paraleloId, "paraleloId");
    Objects.requireNonNull(asignaturaId, "asignaturaId");
    Objects.requireNonNull(docenteId, "docenteId");
    Objects.requireNonNull(nombre, "nombre");
    Objects.requireNonNull(codigo, "codigo");
  }
}

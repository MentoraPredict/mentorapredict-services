package ec.edu.mentora.classroom.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Classroom: one subject taught to one section in one school year.
 *
 * <p>The pair (school year, section, subject) is unique inside an institution, which is what
 * prevents two classrooms for the same class. The institution (tenant) is not part of this object:
 * it comes from the request context and the repository applies it to every row.
 */
public record Aula(
    UUID id,
    int anioLectivo,
    UUID paraleloId,
    UUID asignaturaId,
    UUID docenteId,
    String nombre,
    String codigo,
    EstadoAula estado,
    Instant creadaEn,
    Instant actualizadaEn) {

  public Aula {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(paraleloId, "paraleloId");
    Objects.requireNonNull(asignaturaId, "asignaturaId");
    Objects.requireNonNull(docenteId, "docenteId");
    Objects.requireNonNull(nombre, "nombre");
    Objects.requireNonNull(codigo, "codigo");
    Objects.requireNonNull(estado, "estado");
    Objects.requireNonNull(creadaEn, "creadaEn");
    Objects.requireNonNull(actualizadaEn, "actualizadaEn");
    if (anioLectivo < 2000 || anioLectivo > 2100) {
      throw new IllegalArgumentException("School year out of range: " + anioLectivo);
    }
    if (nombre.isBlank() || codigo.isBlank()) {
      throw new IllegalArgumentException("The classroom name and code cannot be blank");
    }
  }
}

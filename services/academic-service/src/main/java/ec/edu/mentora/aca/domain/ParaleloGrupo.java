package ec.edu.mentora.aca.domain;

import java.util.Objects;
import java.util.UUID;

/** Group of a grade/course offered during a period. */
public record ParaleloGrupo(
    UUID id,
    UUID periodoAcademicoId,
    UUID gradoCursoId,
    CodigoInstitucional codigo,
    CupoAcademico cupo,
    EstadoGrupo estado) {
  public ParaleloGrupo {
    Objects.requireNonNull(id, "Group id is required");
    Objects.requireNonNull(periodoAcademicoId, "Academic period id is required");
    Objects.requireNonNull(gradoCursoId, "Grade/course id is required");
    Objects.requireNonNull(codigo, "Group code is required");
    Objects.requireNonNull(cupo, "Academic capacity is required");
    Objects.requireNonNull(estado, "Group state is required");
  }
}

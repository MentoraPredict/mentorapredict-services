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
    EstadoGrupo estado,
    long version) {
  public static ParaleloGrupo planificado(
      UUID id, UUID periodoAcademicoId, UUID gradoCursoId, DatosParaleloGrupo datos) {
    return new ParaleloGrupo(
        id,
        periodoAcademicoId,
        gradoCursoId,
        new CodigoInstitucional(datos.codigo()),
        new CupoAcademico(datos.capacidad(), 0),
        EstadoGrupo.PLANIFICADO,
        0);
  }

  public ParaleloGrupo {
    Objects.requireNonNull(id, "Group id is required");
    Objects.requireNonNull(periodoAcademicoId, "Academic period id is required");
    Objects.requireNonNull(gradoCursoId, "Grade/course id is required");
    Objects.requireNonNull(codigo, "Group code is required");
    Objects.requireNonNull(cupo, "Academic capacity is required");
    Objects.requireNonNull(estado, "Group state is required");
    if (version < 0) {
      throw new ExcepcionDominioAcademico("Group version cannot be negative");
    }
  }

  public ParaleloGrupo actualizarCupo(int capacidad) {
    return new ParaleloGrupo(
        id,
        periodoAcademicoId,
        gradoCursoId,
        codigo,
        cupo.cambiarCapacidad(capacidad),
        estado,
        Math.addExact(version, 1));
  }
}

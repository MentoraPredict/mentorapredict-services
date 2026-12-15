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
    if (estado == EstadoGrupo.CERRADO) {
      throw new ExcepcionDominioAcademico("Capacity of a closed group cannot be changed");
    }
    return new ParaleloGrupo(
        id,
        periodoAcademicoId,
        gradoCursoId,
        codigo,
        cupo.cambiarCapacidad(capacidad),
        estado,
        Math.addExact(version, 1));
  }

  public ParaleloGrupo abrir() {
    if (estado != EstadoGrupo.PLANIFICADO) {
      throw new ExcepcionDominioAcademico("Only a planned group can be opened");
    }
    return new ParaleloGrupo(
        id,
        periodoAcademicoId,
        gradoCursoId,
        codigo,
        cupo,
        EstadoGrupo.ABIERTO,
        Math.addExact(version, 1));
  }

  public ParaleloGrupo cerrarPlanificado() {
    if (estado != EstadoGrupo.PLANIFICADO || cupo.ocupados() != 0) {
      throw new ExcepcionDominioAcademico("Only a planned unoccupied group can be closed");
    }
    return new ParaleloGrupo(
        id,
        periodoAcademicoId,
        gradoCursoId,
        codigo,
        cupo,
        EstadoGrupo.CERRADO,
        Math.addExact(version, 1));
  }
}

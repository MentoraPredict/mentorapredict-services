package ec.edu.mentora.aca.domain;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Institution's academic calendar period. IDs are supplied by the shared UUID v7 generator. */
public record PeriodoAcademico(
    UUID id,
    CodigoInstitucional codigo,
    String nombre,
    LocalDate fechaInicio,
    LocalDate fechaFin,
    EstadoPeriodoAcademico estado) {
  public static PeriodoAcademico planificado(UUID id, DatosPeriodoAcademico datos) {
    return new PeriodoAcademico(
        id,
        datos.codigo(),
        datos.nombre(),
        datos.fechaInicio(),
        datos.fechaFin(),
        EstadoPeriodoAcademico.PLANIFICADO);
  }

  public PeriodoAcademico {
    Objects.requireNonNull(id, "Period id is required");
    Objects.requireNonNull(codigo, "Period code is required");
    Objects.requireNonNull(nombre, "Period name is required");
    nombre = nombre.strip();
    if (nombre.isBlank()) {
      throw new ExcepcionDominioAcademico("Period name is required");
    }
    Objects.requireNonNull(fechaInicio, "Period start date is required");
    Objects.requireNonNull(fechaFin, "Period end date is required");
    if (fechaFin.isBefore(fechaInicio)) {
      throw new ExcepcionDominioAcademico("Period end date must not precede start date");
    }
    Objects.requireNonNull(estado, "Period state is required");
  }

  public PeriodoAcademico actualizar(DatosPeriodoAcademico datos) {
    if (estado != EstadoPeriodoAcademico.PLANIFICADO) {
      throw new ExcepcionDominioAcademico("Only a planned period can be updated");
    }
    return new PeriodoAcademico(
        id, datos.codigo(), datos.nombre(), datos.fechaInicio(), datos.fechaFin(), estado);
  }

  public PeriodoAcademico activar() {
    if (estado != EstadoPeriodoAcademico.PLANIFICADO) {
      throw new ExcepcionDominioAcademico("Only a planned period can be activated");
    }
    return new PeriodoAcademico(
        id, codigo, nombre, fechaInicio, fechaFin, EstadoPeriodoAcademico.ACTIVO);
  }

  public boolean permiteGestionDeGrupos() {
    return estado == EstadoPeriodoAcademico.PLANIFICADO || estado == EstadoPeriodoAcademico.ACTIVO;
  }
}

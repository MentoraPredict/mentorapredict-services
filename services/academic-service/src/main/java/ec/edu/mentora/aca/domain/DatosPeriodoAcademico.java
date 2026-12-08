package ec.edu.mentora.aca.domain;

import java.time.LocalDate;
import java.util.Objects;

/** Validated calendar and institutional label used to create or update a period. */
public record DatosPeriodoAcademico(
    CodigoInstitucional codigo, String nombre, LocalDate fechaInicio, LocalDate fechaFin) {
  public DatosPeriodoAcademico {
    Objects.requireNonNull(codigo, "Period code is required");
    Objects.requireNonNull(nombre, "Period name is required");
    Objects.requireNonNull(fechaInicio, "Period start date is required");
    Objects.requireNonNull(fechaFin, "Period end date is required");
  }
}

package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.DatosPeriodoAcademico;
import java.time.LocalDate;
import java.util.UUID;

public record ActualizarPeriodoCommand(
    UUID id,
    String codigo,
    String nombre,
    LocalDate fechaInicio,
    LocalDate fechaFin,
    long versionEsperada) {
  public ActualizarPeriodoCommand {
    if (versionEsperada < 0) {
      throw new IllegalArgumentException("Expected version cannot be negative");
    }
  }

  public DatosPeriodoAcademico datosDominio() {
    return new DatosPeriodoAcademico(
        new CodigoInstitucional(codigo), nombre, fechaInicio, fechaFin);
  }
}

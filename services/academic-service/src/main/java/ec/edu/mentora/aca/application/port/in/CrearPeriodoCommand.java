package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.DatosPeriodoAcademico;
import java.time.LocalDate;

public record CrearPeriodoCommand(
    String codigo, String nombre, LocalDate fechaInicio, LocalDate fechaFin) {
  public DatosPeriodoAcademico datosDominio() {
    return new DatosPeriodoAcademico(
        new CodigoInstitucional(codigo), nombre, fechaInicio, fechaFin);
  }
}

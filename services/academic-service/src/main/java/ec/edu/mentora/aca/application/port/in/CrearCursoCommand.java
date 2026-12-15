package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.DatosGradoCurso;
import ec.edu.mentora.aca.domain.EstadoCurso;
import java.util.UUID;

public record CrearCursoCommand(UUID nivelEducativoId, String codigo, String nombre, int orden) {
  public DatosGradoCurso datosDominio() {
    return new DatosGradoCurso(new CodigoInstitucional(codigo), nombre, orden, EstadoCurso.ACTIVO);
  }
}

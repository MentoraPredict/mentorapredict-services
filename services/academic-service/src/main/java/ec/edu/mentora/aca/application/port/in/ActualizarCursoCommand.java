package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.DatosGradoCurso;
import ec.edu.mentora.aca.domain.EstadoCurso;
import java.util.UUID;

public record ActualizarCursoCommand(
    UUID id, UUID nivelEducativoId, String codigo, String nombre, int orden, EstadoCurso estado) {
  public DatosGradoCurso datosDominio() {
    return new DatosGradoCurso(new CodigoInstitucional(codigo), nombre, orden, estado);
  }

  public boolean requiereNivelActivo() {
    return estado == EstadoCurso.ACTIVO;
  }
}

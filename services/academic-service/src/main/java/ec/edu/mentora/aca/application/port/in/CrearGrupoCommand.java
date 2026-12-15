package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.DatosParaleloGrupo;
import java.util.UUID;

public record CrearGrupoCommand(
    UUID periodoAcademicoId, UUID gradoCursoId, String codigo, int capacidad) {
  public DatosParaleloGrupo datosDominio() {
    return new DatosParaleloGrupo(codigo, capacidad);
  }
}

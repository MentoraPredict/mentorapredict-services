package ec.edu.mentora.aca;

import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.EstadoCurso;
import ec.edu.mentora.aca.domain.EstadoNivelEducativo;
import ec.edu.mentora.aca.domain.GradoCurso;
import ec.edu.mentora.aca.domain.NivelEducativo;
import java.util.UUID;

/** Small catalog fixtures for integration tests. */
final class DatosCatalogo {
  private DatosCatalogo() {}

  static NivelEducativo nivel(UUID id) {
    return new NivelEducativo(
        id,
        new CodigoInstitucional("EGB"),
        "Educación General Básica",
        1,
        EstadoNivelEducativo.ACTIVO);
  }

  static GradoCurso curso(UUID id, UUID nivelId) {
    return new GradoCurso(
        id, nivelId, new CodigoInstitucional("OCTAVO"), "Octavo", 1, EstadoCurso.ACTIVO);
  }
}

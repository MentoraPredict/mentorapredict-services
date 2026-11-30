package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.domain.NivelEducativo;

/** Persistence port for institutional education levels. */
public interface NivelEducativoRepositoryPort {
  void guardar(NivelEducativo nivel);
}

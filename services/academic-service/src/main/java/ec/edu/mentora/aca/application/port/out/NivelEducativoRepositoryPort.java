package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.domain.NivelEducativo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for institutional education levels. */
public interface NivelEducativoRepositoryPort {
  void guardar(NivelEducativo nivel);

  Optional<NivelEducativo> buscar(UUID id);

  List<NivelEducativo> listar();

  int actualizar(NivelEducativo nivel);
}

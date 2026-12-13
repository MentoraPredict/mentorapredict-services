package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.aca.domain.NivelEducativo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for institutional education levels. */
public interface NivelEducativoRepositoryPort {
  void guardar(NivelEducativo nivel);

  Optional<NivelEducativo> buscar(UUID id);

  /** Requires a transaction; holds a shared row lock until it completes. */
  Optional<NivelEducativo> buscarParaValidar(UUID id);

  /** Requires a transaction; serializes state changes against dependent creations. */
  Optional<NivelEducativo> buscarParaActualizar(UUID id);

  List<NivelEducativo> listar();

  List<NivelEducativo> pagina(SolicitudPagina solicitud);

  int actualizar(NivelEducativo nivel);
}

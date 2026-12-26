package ec.edu.mentora.content.application.port.out;

import ec.edu.mentora.content.domain.VersionContenido;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Output port of the append-only version history. */
public interface VersionContenidoRepository {

  int siguienteNumero(UUID contenidoId);

  void guardar(VersionContenido version);

  Optional<VersionContenido> buscarPorId(UUID versionId);

  Optional<VersionContenido> buscar(UUID contenidoId, int numero);

  List<VersionContenido> listar(UUID contenidoId);
}

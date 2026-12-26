package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.ReferenciaArchivoRepository;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.ReferenciaArchivo;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** In-memory file projection repository. */
final class ArchivosEnMemoria implements ReferenciaArchivoRepository {

  private final Map<UUID, ReferenciaArchivo> archivos = new LinkedHashMap<>();

  @Override
  public Optional<ReferenciaArchivo> buscar(UUID archivoId) {
    return Optional.ofNullable(archivos.get(archivoId));
  }

  @Override
  public void guardar(ReferenciaArchivo referencia) {
    archivos.put(referencia.archivoId(), referencia);
  }

  void conEstado(UUID tenantId, UUID archivoId, EstadoArchivo estado, Instant ahora) {
    guardar(new ReferenciaArchivo(tenantId, archivoId, estado, null, null, ahora));
  }
}

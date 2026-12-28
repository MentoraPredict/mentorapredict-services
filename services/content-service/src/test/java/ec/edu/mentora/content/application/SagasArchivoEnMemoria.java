package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.SagaArchivoRepository;
import ec.edu.mentora.content.domain.SagaArchivo;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** In-memory upload saga repository with the version-monotonic upsert of the jOOQ adapter. */
@SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
final class SagasArchivoEnMemoria implements SagaArchivoRepository {

  final Map<UUID, SagaArchivo> guardadas = new LinkedHashMap<>();

  @Override
  public Optional<SagaArchivo> buscar(UUID sagaId) {
    return Optional.ofNullable(guardadas.get(sagaId));
  }

  @Override
  public Optional<SagaArchivo> buscarPorArchivo(UUID archivoId) {
    return guardadas.values().stream()
        .filter(saga -> saga.archivoId().equals(archivoId))
        .max(Comparator.comparing(SagaArchivo::creadaEn).thenComparing(SagaArchivo::id));
  }

  @Override
  public List<SagaArchivo> listarAbiertas() {
    return guardadas.values().stream()
        .filter(SagaArchivo::esperaVeredicto)
        .sorted(Comparator.comparing(SagaArchivo::creadaEn).thenComparing(SagaArchivo::id))
        .toList();
  }

  @Override
  public List<UUID> tenants() {
    return guardadas.values().stream().map(SagaArchivo::tenantId).distinct().sorted().toList();
  }

  @Override
  public void guardar(SagaArchivo saga) {
    SagaArchivo previa = guardadas.get(saga.id());
    if (previa == null || saga.version() > previa.version()) {
      guardadas.put(saga.id(), saga);
    }
  }
}

package ec.edu.mentora.content.application.port.out;

import ec.edu.mentora.content.domain.Contenido;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Output port of the published content cache.
 *
 * <p>Every cached view of a classroom is grouped under {@code contenido:<tenant>:<classroom>}, so a
 * new version or an edit invalidates the whole derived set. Only {@code PUBLICADO} contents can be
 * cached: drafts and quarantined contents never enter the cache. A disabled cache uses the no-op
 * adapter, so a deployment without Valkey behaves the same.
 */
public interface CacheContenidoPort {

  /** True when a real cache adapter is enabled; false for the no-op adapter. */
  boolean habilitado();

  /** Returns the cached published contents of the classroom, or empty on a miss or cache error. */
  Optional<List<Contenido>> leerPublicados(UUID tenantId, UUID aulaId);

  /**
   * Stores the published contents of the classroom and routes their identifiers to the classroom.
   */
  void guardarPublicados(UUID tenantId, UUID aulaId, List<Contenido> publicados);

  /** Resolves the classroom of a cached published content to avoid a database lookup on reads. */
  Optional<UUID> buscarAula(UUID tenantId, UUID contenidoId);

  /** Removes every cached view derived from the classroom. */
  void invalidarAula(UUID tenantId, UUID aulaId);
}

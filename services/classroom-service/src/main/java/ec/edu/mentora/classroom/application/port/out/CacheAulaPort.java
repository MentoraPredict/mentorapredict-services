package ec.edu.mentora.classroom.application.port.out;

import java.util.UUID;

/**
 * Output port of the classroom cache.
 *
 * <p>The service owns the cached view of a classroom but not the cache implementation. When the
 * content of a classroom changes, the adapter removes every derived key of that classroom. A
 * disabled cache uses the no-op adapter, so a deployment without Valkey behaves the same.
 */
public interface CacheAulaPort {

  /** Removes every cached view derived from the classroom. */
  void invalidarAula(UUID tenantId, UUID aulaId);
}

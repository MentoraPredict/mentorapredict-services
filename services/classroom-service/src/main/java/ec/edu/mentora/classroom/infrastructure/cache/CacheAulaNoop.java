package ec.edu.mentora.classroom.infrastructure.cache;

import ec.edu.mentora.classroom.application.port.out.CacheAulaPort;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Cache adapter used when Valkey is disabled.
 *
 * <p>A deployment without Valkey must behave exactly like one with it, so invalidation becomes a
 * no-op instead of an error.
 */
@Component
@ConditionalOnProperty(
    name = "mentora.cache.habilitado",
    havingValue = "false",
    matchIfMissing = true)
class CacheAulaNoop implements CacheAulaPort {

  @Override
  public void invalidarAula(UUID tenantId, UUID aulaId) {
    // No cache is configured; there is nothing to invalidate.
  }
}

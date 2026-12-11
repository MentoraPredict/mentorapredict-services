package ec.edu.mentora.classroom.infrastructure.cache;

import ec.edu.mentora.classroom.application.port.out.CacheAulaPort;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Valkey adapter of the classroom cache.
 *
 * <p>Every cached view of a classroom uses the prefix {@code aul:aula:<tenant>:<classroom>}, so a
 * content change deletes the whole derived set. Invalidation is best effort: a cache outage must
 * never fail the business operation, it only leaves a stale entry until its TTL expires.
 */
@Component
@ConditionalOnProperty(name = "mentora.cache.habilitado", havingValue = "true")
class CacheAulaValkey implements CacheAulaPort {

  private static final Logger LOG = LoggerFactory.getLogger(CacheAulaValkey.class);
  private static final String PATRON = "aul:aula:%s:%s*";

  private final StringRedisTemplate redis;

  CacheAulaValkey(StringRedisTemplate redis) {
    this.redis = redis;
  }

  @Override
  public void invalidarAula(UUID tenantId, UUID aulaId) {
    String patron = PATRON.formatted(tenantId, aulaId);
    try {
      @Nullable Set<String> claves = redis.keys(patron);
      if (claves != null && !claves.isEmpty()) {
        redis.delete(claves);
      }
    } catch (RuntimeException fallo) {
      LOG.warn("Could not invalidate the cache of classroom {}", aulaId, fallo);
    }
  }
}

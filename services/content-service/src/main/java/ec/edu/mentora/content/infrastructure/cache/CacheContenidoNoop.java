package ec.edu.mentora.content.infrastructure.cache;

import ec.edu.mentora.content.application.port.out.CacheContenidoPort;
import ec.edu.mentora.content.domain.Contenido;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Cache adapter used when Valkey is disabled.
 *
 * <p>A deployment without Valkey must behave exactly like one with it, so reads always miss and
 * invalidation becomes a no-op instead of an error.
 */
@Component
@ConditionalOnProperty(
    name = "mentora.cache.habilitado",
    havingValue = "false",
    matchIfMissing = true)
class CacheContenidoNoop implements CacheContenidoPort {

  @Override
  public boolean habilitado() {
    return false;
  }

  @Override
  public Optional<List<Contenido>> leerPublicados(UUID tenantId, UUID aulaId) {
    return Optional.empty();
  }

  @Override
  public void guardarPublicados(UUID tenantId, UUID aulaId, List<Contenido> publicados) {
    // No cache is configured; there is nothing to store.
  }

  @Override
  public Optional<UUID> buscarAula(UUID tenantId, UUID contenidoId) {
    return Optional.empty();
  }

  @Override
  public void invalidarAula(UUID tenantId, UUID aulaId) {
    // No cache is configured; there is nothing to invalidate.
  }
}

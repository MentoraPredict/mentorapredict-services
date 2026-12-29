package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.CacheContenidoPort;
import ec.edu.mentora.content.application.port.out.ContenidoRepository;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoContenido;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Orchestrates the read-through cache of published contents and its invalidation.
 *
 * <p>Only the owned classroom view keyed by {@code contenido:<tenant>:<classroom>} is cached. A
 * version or an edit invalidates the classroom after the transaction commits, so readers never
 * repopulate the old view between the write and the commit. The cache stores published contents
 * only: drafts and quarantined contents are never written or served from it.
 */
@Component
public class CacheContenidoAplicacion {

  private final ContenidoRepository contenidos;
  private final CacheContenidoPort cache;
  private final MetricasCacheContenido metricas;

  public CacheContenidoAplicacion(
      ContenidoRepository contenidos, CacheContenidoPort cache, MetricasCacheContenido metricas) {
    this.contenidos = contenidos;
    this.cache = cache;
    this.metricas = metricas;
  }

  /** True when a real cache is configured. */
  public boolean habilitado() {
    return cache.habilitado();
  }

  /** Returns the published contents of the classroom, loading and caching them on a miss. */
  public List<Contenido> publicadosDeAula(UUID tenantId, UUID aulaId) {
    Optional<List<Contenido>> guardados = cache.leerPublicados(tenantId, aulaId);
    if (guardados.isPresent()) {
      metricas.registrarAcierto();
      return guardados.get();
    }
    metricas.registrarFallo();
    List<Contenido> publicados = contenidos.listar(aulaId, null, EstadoContenido.PUBLICADO, null);
    cache.guardarPublicados(tenantId, aulaId, publicados);
    return publicados;
  }

  /** Resolves a cached published content through its classroom pointer, if both are cached. */
  public Optional<Contenido> buscarPublicado(UUID tenantId, UUID contenidoId) {
    if (!cache.habilitado()) {
      return Optional.empty();
    }
    Optional<UUID> aulaId = cache.buscarAula(tenantId, contenidoId);
    if (aulaId.isEmpty()) {
      return Optional.empty();
    }
    return publicadosDeAula(tenantId, aulaId.get()).stream()
        .filter(contenido -> contenido.id().equals(contenidoId))
        .findFirst();
  }

  /** Warms the classroom cache after a read that missed its pointer. */
  public void calentarAula(UUID tenantId, UUID aulaId) {
    if (cache.habilitado()) {
      publicadosDeAula(tenantId, aulaId);
    }
  }

  /**
   * Invalidates the classroom view after the current transaction commits, or immediately when there
   * is no transaction.
   */
  public void invalidarAula(UUID tenantId, UUID aulaId) {
    if (!cache.habilitado()) {
      return;
    }
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              cache.invalidarAula(tenantId, aulaId);
            }
          });
      return;
    }
    cache.invalidarAula(tenantId, aulaId);
  }
}

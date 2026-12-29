package ec.edu.mentora.content.infrastructure.cache;

import ec.edu.mentora.content.application.port.out.CacheContenidoPort;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoContenido;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Valkey adapter of the published content cache.
 *
 * <p>Every cached view of a classroom uses the key {@code contenido:<tenant>:<classroom>} with a
 * one-hour TTL, and a small {@code contenido:<tenant>:<content>:aula} pointer routes reads by
 * content identifier to its classroom. Only {@code PUBLICADO} contents are stored. Cache failures
 * are best-effort: a Valkey outage degrades to a repository read and never fails the business
 * operation.
 */
@Component
@ConditionalOnProperty(name = "mentora.cache.habilitado", havingValue = "true")
class CacheContenidoValkey implements CacheContenidoPort {

  private static final Logger LOG = LoggerFactory.getLogger(CacheContenidoValkey.class);
  private static final String CLAVE_AULA = "contenido:%s:%s";
  private static final String CLAVE_AULA_DE_CONTENIDO = "contenido:%s:%s:aula";
  private static final TypeReference<List<Contenido>> LISTA = new TypeReference<>() {};

  private final StringRedisTemplate redis;
  private final ObjectMapper json;
  private final Duration ttl;

  CacheContenidoValkey(
      StringRedisTemplate redis,
      ObjectMapper json,
      @Value("${mentora.cache.contenido-ttl:PT1H}") Duration ttl) {
    this.redis = redis;
    this.json = json;
    this.ttl = ttl;
  }

  @Override
  public boolean habilitado() {
    return true;
  }

  @Override
  public Optional<List<Contenido>> leerPublicados(UUID tenantId, UUID aulaId) {
    try {
      @Nullable String valor = redis.opsForValue().get(claveAula(tenantId, aulaId));
      if (valor == null) {
        return Optional.empty();
      }
      List<Contenido> publicados =
          json.readValue(valor, LISTA).stream()
              .filter(contenido -> contenido.estado() == EstadoContenido.PUBLICADO)
              .toList();
      return Optional.of(publicados);
    } catch (RuntimeException fallo) {
      LOG.warn("Could not read the published content cache of classroom {}", aulaId, fallo);
      return Optional.empty();
    }
  }

  @Override
  public void guardarPublicados(UUID tenantId, UUID aulaId, List<Contenido> publicados) {
    List<Contenido> seguros =
        publicados.stream()
            .filter(contenido -> contenido.estado() == EstadoContenido.PUBLICADO)
            .toList();
    try {
      redis.opsForValue().set(claveAula(tenantId, aulaId), json.writeValueAsString(seguros), ttl);
      for (Contenido contenido : seguros) {
        redis
            .opsForValue()
            .set(claveAulaDeContenido(tenantId, contenido.id()), aulaId.toString(), ttl);
      }
    } catch (RuntimeException fallo) {
      LOG.warn("Could not store the published content cache of classroom {}", aulaId, fallo);
    }
  }

  @Override
  public Optional<UUID> buscarAula(UUID tenantId, UUID contenidoId) {
    try {
      @Nullable String valor = redis.opsForValue().get(claveAulaDeContenido(tenantId, contenidoId));
      return valor == null ? Optional.empty() : Optional.of(UUID.fromString(valor));
    } catch (RuntimeException fallo) {
      LOG.warn("Could not resolve the cached classroom of content {}", contenidoId, fallo);
      return Optional.empty();
    }
  }

  @Override
  public void invalidarAula(UUID tenantId, UUID aulaId) {
    String claveAula = claveAula(tenantId, aulaId);
    List<String> claves = clavesAEliminar(tenantId, aulaId, claveAula);
    try {
      redis.delete(claves);
    } catch (RuntimeException fallo) {
      LOG.warn("Could not invalidate the published content cache of classroom {}", aulaId, fallo);
    }
  }

  private List<String> clavesAEliminar(UUID tenantId, UUID aulaId, String claveAula) {
    List<String> claves = new ArrayList<>();
    claves.add(claveAula);
    try {
      @Nullable String valor = redis.opsForValue().get(claveAula);
      if (valor != null) {
        for (Contenido contenido : json.readValue(valor, LISTA)) {
          claves.add(claveAulaDeContenido(tenantId, contenido.id()));
        }
      }
    } catch (RuntimeException fallo) {
      LOG.warn("Could not read the cached content ids of classroom {}", aulaId, fallo);
    }
    return claves;
  }

  private static String claveAula(UUID tenantId, UUID aulaId) {
    return CLAVE_AULA.formatted(tenantId, aulaId);
  }

  private static String claveAulaDeContenido(UUID tenantId, UUID contenidoId) {
    return CLAVE_AULA_DE_CONTENIDO.formatted(tenantId, contenidoId);
  }
}

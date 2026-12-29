package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.CacheContenidoPort;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoContenido;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** In-memory published content cache with the key and TTL semantics of the Valkey adapter. */
@SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
final class CacheContenidoEnMemoria implements CacheContenidoPort {

  final Map<String, List<Contenido>> aulas = new LinkedHashMap<>();
  final Map<String, UUID> aulaPorContenido = new LinkedHashMap<>();
  int invalidaciones;
  boolean habilitado = true;

  @Override
  public boolean habilitado() {
    return habilitado;
  }

  @Override
  public Optional<List<Contenido>> leerPublicados(UUID tenantId, UUID aulaId) {
    List<Contenido> guardados = aulas.get(claveAula(tenantId, aulaId));
    if (guardados == null) {
      return Optional.empty();
    }
    return Optional.of(
        guardados.stream()
            .filter(contenido -> contenido.estado() == EstadoContenido.PUBLICADO)
            .toList());
  }

  @Override
  public void guardarPublicados(UUID tenantId, UUID aulaId, List<Contenido> publicados) {
    List<Contenido> seguros =
        publicados.stream()
            .filter(contenido -> contenido.estado() == EstadoContenido.PUBLICADO)
            .toList();
    aulas.put(claveAula(tenantId, aulaId), seguros);
    for (Contenido contenido : seguros) {
      aulaPorContenido.put(claveContenido(tenantId, contenido.id()), aulaId);
    }
  }

  @Override
  public Optional<UUID> buscarAula(UUID tenantId, UUID contenidoId) {
    return Optional.ofNullable(aulaPorContenido.get(claveContenido(tenantId, contenidoId)));
  }

  @Override
  public void invalidarAula(UUID tenantId, UUID aulaId) {
    aulas.remove(claveAula(tenantId, aulaId));
    aulaPorContenido
        .entrySet()
        .removeIf(
            entrada ->
                entrada.getKey().startsWith(tenantId + ":") && entrada.getValue().equals(aulaId));
    invalidaciones++;
  }

  boolean contienePublicado(UUID tenantId, UUID aulaId, UUID contenidoId) {
    List<Contenido> guardados = aulas.get(claveAula(tenantId, aulaId));
    return guardados != null
        && guardados.stream().anyMatch(contenido -> contenido.id().equals(contenidoId));
  }

  private static String claveAula(UUID tenantId, UUID aulaId) {
    return tenantId + ":" + aulaId;
  }

  private static String claveContenido(UUID tenantId, UUID contenidoId) {
    return tenantId + ":" + contenidoId;
  }
}

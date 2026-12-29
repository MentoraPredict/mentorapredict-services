package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.ContenidoRepository;
import ec.edu.mentora.content.application.port.out.CuarentenaRepository;
import ec.edu.mentora.content.application.port.out.EventoOutboxPort;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.Cuarentena;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.MotivosArchivo;
import ec.edu.mentora.platform.id.IdGenerator;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Moves every content that references a blocked file to quarantine and emits {@code
 * ContenidoEnCuarentena} once per content.
 */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Component
public class CuarentenaService {

  private static final int MAX_MOTIVO = 500;

  private final ContenidoRepository contenidos;
  private final CuarentenaRepository cuarentenas;
  private final EventoOutboxPort outbox;
  private final EventosContenido eventos;
  private final MetricasArchivos metricas;
  private final IdGenerator ids;
  private final CacheContenidoAplicacion cache;

  public CuarentenaService(
      ContenidoRepository contenidos,
      CuarentenaRepository cuarentenas,
      EventoOutboxPort outbox,
      EventosContenido eventos,
      MetricasArchivos metricas,
      IdGenerator ids,
      CacheContenidoAplicacion cache) {
    this.contenidos = contenidos;
    this.cuarentenas = cuarentenas;
    this.outbox = outbox;
    this.eventos = eventos;
    this.metricas = metricas;
    this.ids = ids;
    this.cache = cache;
  }

  /** Quarantines every content that references the file and records the reason. */
  public void cuarentenar(
      UUID tenantId,
      UUID archivoId,
      @Nullable String motivo,
      @Nullable UUID eventoId,
      Instant momento) {
    metricas.marcarEnCuarentena(archivoId);
    String razon = limitar(motivo);
    Set<UUID> aulas = new LinkedHashSet<>();
    for (Contenido contenido : contenidos.buscarPorArchivo(archivoId)) {
      aulas.add(contenido.aulaId());
      boolean cambio = contenido.estado() != EstadoContenido.EN_CUARENTENA;
      Contenido enCuarentena = contenido.enCuarentena(momento);
      if (cambio && !contenidos.actualizar(enCuarentena, contenido.version())) {
        continue;
      }
      Cuarentena cuarentena =
          new Cuarentena(
              ids.newId(), tenantId, contenido.id(), archivoId, razon, eventoId, momento);
      if (!cuarentenas.tieneActiva(contenido.id(), archivoId)) {
        cuarentenas.guardar(cuarentena);
      }
      if (cambio) {
        outbox.guardar(eventos.contenidoEnCuarentena(tenantId, contenido, cuarentena));
      }
    }
    aulas.forEach(aulaId -> cache.invalidarAula(tenantId, aulaId));
  }

  static String limitar(@Nullable String motivo) {
    String limpio = motivo == null ? "" : motivo.trim();
    if (limpio.isEmpty()) {
      return MotivosArchivo.DECISION_POR_DEFECTO;
    }
    return limpio.length() <= MAX_MOTIVO ? limpio : limpio.substring(0, MAX_MOTIVO);
  }
}

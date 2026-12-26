package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.ContenidoRepository;
import ec.edu.mentora.content.application.port.out.CuarentenaRepository;
import ec.edu.mentora.content.application.port.out.EventoInboxPort;
import ec.edu.mentora.content.application.port.out.EventoOutboxPort;
import ec.edu.mentora.content.application.port.out.ProyeccionRepository;
import ec.edu.mentora.content.application.port.out.ReferenciaArchivoRepository;
import ec.edu.mentora.content.domain.AulaProyectada;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.Cuarentena;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.ReferenciaArchivo;
import ec.edu.mentora.content.domain.UnidadProyectada;
import ec.edu.mentora.platform.id.IdGenerator;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies the AUL, FIL and content-related projections that CNT consumes.
 *
 * <p>Every handler is idempotent by envelope event identifier through the inbox table. A file that
 * is quarantined, rejected or removed moves every content that references it to EN_CUARENTENA,
 * records the quarantine and emits {@code ContenidoEnCuarentena}, so the student view immediately
 * hides it.
 */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Service
public class ProcesadorEventosCnt {

  private static final int MAX_MOTIVO = 500;

  private final EventoInboxPort inbox;
  private final ProyeccionRepository proyecciones;
  private final ReferenciaArchivoRepository archivos;
  private final ContenidoRepository contenidos;
  private final CuarentenaRepository cuarentenas;
  private final EventoOutboxPort outbox;
  private final EventosContenido eventos;
  private final IdGenerator ids;

  public ProcesadorEventosCnt(
      EventoInboxPort inbox,
      ProyeccionRepository proyecciones,
      ReferenciaArchivoRepository archivos,
      ContenidoRepository contenidos,
      CuarentenaRepository cuarentenas,
      EventoOutboxPort outbox,
      EventosContenido eventos,
      IdGenerator ids) {
    this.inbox = inbox;
    this.proyecciones = proyecciones;
    this.archivos = archivos;
    this.contenidos = contenidos;
    this.cuarentenas = cuarentenas;
    this.outbox = outbox;
    this.eventos = eventos;
    this.ids = ids;
  }

  /** Projects {@code UnidadPublicada} from {@code mp.aul.unidad.v1}. */
  @Transactional
  public void procesarUnidadPublicada(
      UUID eventoId,
      UUID tenantId,
      UUID unidadId,
      UUID aulaId,
      String titulo,
      int orden,
      Instant publicadaEn) {
    ContextoSolicitud.ejecutarEnTenant(
        tenantId,
        () -> {
          if (!inbox.intentarMarcar(eventoId)) {
            return;
          }
          proyecciones.guardarUnidad(
              new UnidadProyectada(unidadId, aulaId, titulo, orden, publicadaEn));
        });
  }

  /** Projects {@code AulaCreada} from {@code mp.aul.aula.v1}. */
  @Transactional
  public void procesarAulaCreada(
      UUID eventoId, UUID tenantId, UUID aulaId, UUID docenteId, String nombre, String estado) {
    ContextoSolicitud.ejecutarEnTenant(
        tenantId,
        () -> {
          if (!inbox.intentarMarcar(eventoId)) {
            return;
          }
          proyecciones.guardarAula(new AulaProyectada(aulaId, docenteId, nombre, estado));
        });
  }

  /**
   * Projects {@code ArchivoSubido} from {@code mp.fil.archivo.v1}. A clean or missing revision
   * state releases the file; CUARENTENA or RECHAZADO quarantines its contents.
   */
  @Transactional
  public void procesarArchivoSubido(
      UUID eventoId,
      UUID tenantId,
      UUID archivoId,
      @Nullable String tipoMime,
      @Nullable Long tamanoBytes,
      @Nullable String estadoRevision,
      Instant ocurridoEn) {
    ContextoSolicitud.ejecutarEnTenant(
        tenantId,
        () -> {
          if (!inbox.intentarMarcar(eventoId)) {
            return;
          }
          EstadoArchivo estado = estadoDesdeRevision(estadoRevision);
          ReferenciaArchivo referencia =
              new ReferenciaArchivo(tenantId, archivoId, estado, tipoMime, tamanoBytes, ocurridoEn);
          archivos.guardar(referencia);
          if (estado.bloqueaPublicacion()) {
            cuarentenar(
                tenantId,
                archivoId,
                "The antivirus revision did not release the file",
                eventoId,
                ocurridoEn);
          }
        });
  }

  /** Projects {@code ArchivoEliminado} from {@code mp.fil.archivo.v1}. */
  @Transactional
  public void procesarArchivoEliminado(
      UUID eventoId, UUID tenantId, UUID archivoId, @Nullable String motivo, Instant ocurridoEn) {
    ContextoSolicitud.ejecutarEnTenant(
        tenantId,
        () -> {
          if (!inbox.intentarMarcar(eventoId)) {
            return;
          }
          Optional<ReferenciaArchivo> existente = archivos.buscar(archivoId);
          String mime = existente.map(ReferenciaArchivo::tipoMime).orElse(null);
          Long tamano = existente.map(ReferenciaArchivo::tamanoBytes).orElse(null);
          ReferenciaArchivo eliminada =
              new ReferenciaArchivo(
                  tenantId, archivoId, EstadoArchivo.ELIMINADO, mime, tamano, ocurridoEn);
          archivos.guardar(eliminada);
          String razon =
              motivo == null || motivo.isBlank() ? "The file was removed by file-service" : motivo;
          cuarentenar(tenantId, archivoId, razon, eventoId, ocurridoEn);
        });
  }

  private void cuarentenar(
      UUID tenantId, UUID archivoId, String motivo, UUID eventoId, Instant ocurridoEn) {
    String razon = limitar(motivo);
    for (Contenido contenido : contenidos.buscarPorArchivo(archivoId)) {
      boolean cambio = contenido.estado() != EstadoContenido.EN_CUARENTENA;
      Contenido enCuarentena = contenido.enCuarentena(ocurridoEn);
      if (cambio && !contenidos.actualizar(enCuarentena, contenido.version())) {
        continue;
      }
      Cuarentena cuarentena =
          new Cuarentena(
              ids.newId(), tenantId, contenido.id(), archivoId, razon, eventoId, ocurridoEn);
      if (!cuarentenas.tieneActiva(contenido.id(), archivoId)) {
        cuarentenas.guardar(cuarentena);
      }
      if (cambio) {
        outbox.guardar(eventos.contenidoEnCuarentena(tenantId, contenido, cuarentena));
      }
    }
  }

  private static EstadoArchivo estadoDesdeRevision(@Nullable String estadoRevision) {
    if (estadoRevision == null || estadoRevision.isBlank()) {
      return EstadoArchivo.DISPONIBLE;
    }
    return switch (estadoRevision.trim().toUpperCase(java.util.Locale.ROOT)) {
      case "CUARENTENA" -> EstadoArchivo.CUARENTENA;
      case "RECHAZADO", "RECHAZADA" -> EstadoArchivo.RECHAZADO;
      case "ELIMINADO" -> EstadoArchivo.ELIMINADO;
      default -> EstadoArchivo.DISPONIBLE;
    };
  }

  private static String limitar(String motivo) {
    String limpio = motivo == null ? "" : motivo.trim();
    if (limpio.isEmpty()) {
      return "Quarantine decision from file-service";
    }
    return limpio.length() <= MAX_MOTIVO ? limpio : limpio.substring(0, MAX_MOTIVO);
  }
}

package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.EventoInboxPort;
import ec.edu.mentora.content.application.port.out.ProyeccionRepository;
import ec.edu.mentora.content.domain.AulaProyectada;
import ec.edu.mentora.content.domain.UnidadProyectada;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies the AUL and FIL projections that CNT consumes.
 *
 * <p>Every handler is idempotent by envelope event identifier through the inbox table. The file
 * events are delegated to {@link SagaArchivoService}, which applies the antivirus verdict or
 * removal to the upload saga and quarantines the affected contents.
 */
@SuppressWarnings("checkstyle:ParameterNumber")
@Service
public class ProcesadorEventosCnt {

  private final EventoInboxPort inbox;
  private final ProyeccionRepository proyecciones;
  private final SagaArchivoService sagas;

  public ProcesadorEventosCnt(
      EventoInboxPort inbox, ProyeccionRepository proyecciones, SagaArchivoService sagas) {
    this.inbox = inbox;
    this.proyecciones = proyecciones;
    this.sagas = sagas;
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

  /** Projects {@code AulaCerrada} from {@code mp.aul.aula.v1}. */
  @Transactional
  public void procesarAulaCerrada(UUID eventoId, UUID tenantId, UUID aulaId, Instant cerradaEn) {
    ContextoSolicitud.ejecutarEnTenant(
        tenantId,
        () -> {
          if (!inbox.intentarMarcar(eventoId)) {
            return;
          }
          proyecciones.marcarAulaCerrada(aulaId, cerradaEn);
        });
  }

  /**
   * Projects {@code ArchivoSubido} from {@code mp.fil.archivo.v1}. A saga waiting for the verdict
   * publishes a clean file once or quarantines a rejected one; without a saga the revision state
   * releases or quarantines the file reference.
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
          sagas.procesarSubida(
              eventoId, tenantId, archivoId, tipoMime, tamanoBytes, estadoRevision, ocurridoEn);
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
          sagas.procesarEliminacion(eventoId, tenantId, archivoId, motivo, ocurridoEn);
        });
  }
}

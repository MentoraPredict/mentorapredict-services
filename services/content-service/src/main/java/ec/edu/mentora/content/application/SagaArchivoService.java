package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ContenidoRepository;
import ec.edu.mentora.content.application.port.out.EventoOutboxPort;
import ec.edu.mentora.content.application.port.out.ReferenciaArchivoRepository;
import ec.edu.mentora.content.application.port.out.SagaArchivoRepository;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.EstadoSagaArchivo;
import ec.edu.mentora.content.domain.MotivosArchivo;
import ec.edu.mentora.content.domain.SagaArchivo;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs the file saga of content uploads: applies the antivirus verdicts projected from {@code
 * mp.fil.archivo.v1}, retries one analysis request after the deadline, quarantines files whose
 * verdict never arrives and exposes the pending reconciliation report and its reprocess.
 *
 * <p>A clean verdict publishes the content through {@link PublicadorContenido} at most once. An
 * infected, rejected, removed or timed-out file moves the content to quarantine and never publishes
 * it.
 */
@SuppressWarnings({
  "checkstyle:ClassFanOutComplexity",
  "checkstyle:ParameterNumber",
  "checkstyle:CyclomaticComplexity"
})
@Service
public class SagaArchivoService {

  private final ContenidoRepository contenidos;
  private final SagaArchivoRepository sagas;
  private final EventoOutboxPort outbox;
  private final EventosContenido eventos;
  private final AccesoContenido acceso;
  private final AplicadorSagaArchivo aplicador;
  private final ClockProvider reloj;
  private final int maxReintentos;
  private final Duration plazoVeredicto;

  @SuppressFBWarnings(
      value = "CT_CONSTRUCTOR_THROW",
      justification = "Fail-fast validation of the retry limit and verdict deadline.")
  public SagaArchivoService(
      ContenidoRepository contenidos,
      ReferenciaArchivoRepository archivos,
      SagaArchivoRepository sagas,
      CuarentenaService cuarentenas,
      EventoOutboxPort outbox,
      EventosContenido eventos,
      AccesoContenido acceso,
      PublicadorContenido publicador,
      ClockProvider reloj,
      IdGenerator ids,
      @Value("${cnt.saga.max-reintentos:1}") int maxReintentos,
      @Value("${cnt.saga.plazo-veredicto:PT10M}") Duration plazoVeredicto) {
    if (maxReintentos < 0 || maxReintentos > 10) {
      throw new IllegalArgumentException("The analysis retry limit must be between 0 and 10");
    }
    if (plazoVeredicto.isNegative() || plazoVeredicto.isZero()) {
      throw new IllegalArgumentException("The verdict deadline must be positive");
    }
    this.contenidos = contenidos;
    this.sagas = sagas;
    this.outbox = outbox;
    this.eventos = eventos;
    this.acceso = acceso;
    this.aplicador =
        new AplicadorSagaArchivo(
            contenidos,
            archivos,
            sagas,
            cuarentenas,
            outbox,
            eventos,
            acceso,
            publicador,
            ids,
            plazoVeredicto);
    this.reloj = reloj;
    this.maxReintentos = maxReintentos;
    this.plazoVeredicto = plazoVeredicto;
  }

  /** Applies an {@code ArchivoSubido} event of the current tenant. */
  @Transactional
  public void procesarSubida(
      UUID eventoId,
      UUID tenantId,
      UUID archivoId,
      @Nullable String tipoMime,
      @Nullable Long tamanoBytes,
      @Nullable String estadoRevision,
      Instant ocurridoEn) {
    Optional<SagaArchivo> existente = sagas.buscarPorArchivo(archivoId);
    if (existente.isEmpty()) {
      aplicador.procesarSubidaSinSaga(
          tenantId, archivoId, tipoMime, tamanoBytes, estadoRevision, eventoId, ocurridoEn);
      return;
    }
    aplicador.aplicarSubidaSaga(
        existente.get(),
        eventoId,
        tenantId,
        archivoId,
        tipoMime,
        tamanoBytes,
        estadoRevision,
        ocurridoEn);
  }

  /** Applies an {@code ArchivoEliminado} event of the current tenant. */
  @Transactional
  public void procesarEliminacion(
      UUID eventoId, UUID tenantId, UUID archivoId, @Nullable String motivo, Instant ocurridoEn) {
    aplicador.procesarEliminacion(eventoId, tenantId, archivoId, motivo, ocurridoEn);
  }

  /**
   * Processes every open saga of every institution: a missing verdict gets one analysis retry and
   * then quarantines the file and its content. Returns the number of actions applied.
   */
  @Transactional
  public int procesarVencimientos() {
    Instant ahora = reloj.clock().instant();
    int acciones = 0;
    for (UUID tenantId : sagas.tenants()) {
      acciones +=
          ContextoSolicitud.enTenant(tenantId, () -> procesarVencimientosDe(tenantId, ahora));
    }
    return acciones;
  }

  /** Lists the open sagas of contents owned by the actor for the reconciliation report. */
  @Transactional(readOnly = true)
  public List<SagaArchivo> listarPendientes(Actor actor) {
    if (!actor.esDocente()) {
      throw new AccessDeniedException("Only a classroom teacher can reconcile upload sagas");
    }
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () ->
            sagas.listarAbiertas().stream()
                .filter(
                    saga ->
                        contenidos
                            .buscar(saga.contenidoId())
                            .map(contenido -> acceso.esPropietario(actor, contenido))
                            .orElse(false))
                .toList());
  }

  /** Sends another analysis request for an unjudged file of a saga owned by the actor. */
  @Transactional
  public SagaArchivo reprocesar(UUID sagaId, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          SagaArchivo saga =
              sagas
                  .buscar(sagaId)
                  .orElseThrow(
                      () ->
                          new NotFoundException(
                              "CNT-SAGA-404", "Upload saga not found: " + sagaId));
          Contenido contenido =
              contenidos
                  .buscar(saga.contenidoId())
                  .orElseThrow(
                      () ->
                          new NotFoundException(
                              "CNT-404", "Content not found: " + saga.contenidoId()));
          acceso.exigirPropietario(actor, contenido);
          if (!saga.esperaVeredicto()) {
            throw new ConflictException(
                "CNT-SAGA-RESUELTA", "The upload saga already has a verdict");
          }
          if (saga.estado() != EstadoSagaArchivo.EN_ANALISIS) {
            throw new ConflictException(
                "CNT-SAGA-SIN-SUBIDA", "The upload of the signed link has not been confirmed yet");
          }
          Instant ahora = reloj.clock().instant();
          SagaArchivo reintentada = saga.conReintento(ahora, ahora.plus(plazoVeredicto));
          sagas.guardar(reintentada);
          outbox.guardar(
              eventos.comandoAnalizarArchivo(
                  actor.tenantId(), reintentada, reintentada.intentosAnalisis(), ahora));
          return reintentada;
        });
  }

  private int procesarVencimientosDe(UUID tenantId, Instant ahora) {
    int acciones = 0;
    for (SagaArchivo saga : sagas.listarAbiertas()) {
      if (!saga.vencidaEn(ahora)) {
        continue;
      }
      if (saga.estado() == EstadoSagaArchivo.ENLACE_EMITIDO) {
        aplicador.cuarentenarSaga(
            saga,
            tenantId,
            null,
            MotivosArchivo.ENLACE_VENCIDO,
            EstadoArchivo.CUARENTENA,
            null,
            null,
            ahora);
      } else if (saga.puedeReintentar(maxReintentos)) {
        SagaArchivo reintentada = saga.conReintento(ahora, ahora.plus(plazoVeredicto));
        sagas.guardar(reintentada);
        outbox.guardar(
            eventos.comandoAnalizarArchivo(
                tenantId, reintentada, reintentada.intentosAnalisis(), ahora));
      } else {
        aplicador.cuarentenarSaga(
            saga,
            tenantId,
            null,
            MotivosArchivo.VEREDICTO_VENCIDO,
            EstadoArchivo.CUARENTENA,
            null,
            null,
            ahora);
      }
      acciones++;
    }
    return acciones;
  }
}

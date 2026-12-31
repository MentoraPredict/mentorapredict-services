package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.ContenidoRepository;
import ec.edu.mentora.content.application.port.out.EventoOutboxPort;
import ec.edu.mentora.content.application.port.out.ReferenciaArchivoRepository;
import ec.edu.mentora.content.application.port.out.SagaArchivoRepository;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.EstadoSagaArchivo;
import ec.edu.mentora.content.domain.MotivosArchivo;
import ec.edu.mentora.content.domain.ReferenciaArchivo;
import ec.edu.mentora.content.domain.SagaArchivo;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.platform.id.IdGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Applies the upload confirmations and antivirus verdicts of {@code mp.fil.archivo.v1} to the
 * upload saga and its file reference, and publishes or quarantines the content accordingly.
 *
 * <p>Kept package-private as the transition engine of {@link SagaArchivoService}; the public use
 * cases own the transaction and tenant boundaries.
 */
@SuppressWarnings({
  "checkstyle:ClassFanOutComplexity",
  "checkstyle:ParameterNumber",
  "checkstyle:CyclomaticComplexity"
})
final class AplicadorSagaArchivo {

  private final ContenidoRepository contenidos;
  private final ReferenciaArchivoRepository archivos;
  private final SagaArchivoRepository sagas;
  private final CuarentenaService cuarentenas;
  private final EventoOutboxPort outbox;
  private final EventosContenido eventos;
  private final AccesoContenido acceso;
  private final PublicadorContenido publicador;
  private final IdGenerator ids;
  private final Duration plazoVeredicto;

  AplicadorSagaArchivo(
      ContenidoRepository contenidos,
      ReferenciaArchivoRepository archivos,
      SagaArchivoRepository sagas,
      CuarentenaService cuarentenas,
      EventoOutboxPort outbox,
      EventosContenido eventos,
      AccesoContenido acceso,
      PublicadorContenido publicador,
      IdGenerator ids,
      Duration plazoVeredicto) {
    this.contenidos = contenidos;
    this.archivos = archivos;
    this.sagas = sagas;
    this.cuarentenas = cuarentenas;
    this.outbox = outbox;
    this.eventos = eventos;
    this.acceso = acceso;
    this.publicador = publicador;
    this.ids = ids;
    this.plazoVeredicto = plazoVeredicto;
  }

  void procesarSubidaSinSaga(
      UUID tenantId,
      UUID archivoId,
      @Nullable String tipoMime,
      @Nullable Long tamanoBytes,
      @Nullable String estadoRevision,
      UUID eventoId,
      Instant ocurridoEn) {
    EstadoArchivo estado = estadoDesdeRevision(estadoRevision);
    archivos.guardar(
        new ReferenciaArchivo(tenantId, archivoId, estado, tipoMime, tamanoBytes, ocurridoEn));
    if (estado.bloqueaPublicacion()) {
      cuarentenas.cuarentenar(
          tenantId, archivoId, MotivosArchivo.REVISION_NO_LIBERO, eventoId, ocurridoEn);
    }
  }

  void procesarEliminacion(
      UUID eventoId, UUID tenantId, UUID archivoId, @Nullable String motivo, Instant ocurridoEn) {
    Optional<ReferenciaArchivo> existente = archivos.buscar(archivoId);
    String mime = existente.map(ReferenciaArchivo::tipoMime).orElse(null);
    Long tamano = existente.map(ReferenciaArchivo::tamanoBytes).orElse(null);
    archivos.guardar(
        new ReferenciaArchivo(
            tenantId, archivoId, EstadoArchivo.ELIMINADO, mime, tamano, ocurridoEn));
    String razon =
        motivo == null || motivo.isBlank() ? MotivosArchivo.ELIMINADO_POR_DEFECTO : motivo;
    Optional<SagaArchivo> saga = sagas.buscarPorArchivo(archivoId);
    if (saga.isPresent() && saga.get().estado() != EstadoSagaArchivo.EN_CUARENTENA) {
      cuarentenarSaga(
          saga.get(),
          tenantId,
          eventoId,
          CuarentenaService.limitar(razon),
          EstadoArchivo.ELIMINADO,
          mime,
          tamano,
          ocurridoEn);
      return;
    }
    if (saga.isEmpty()) {
      cuarentenas.cuarentenar(tenantId, archivoId, razon, eventoId, ocurridoEn);
    }
  }

  void aplicarSubidaSaga(
      SagaArchivo saga,
      UUID eventoId,
      UUID tenantId,
      UUID archivoId,
      @Nullable String tipoMime,
      @Nullable Long tamanoBytes,
      @Nullable String estadoRevision,
      Instant ocurridoEn) {
    if (saga.estado() == EstadoSagaArchivo.EN_CUARENTENA) {
      EstadoArchivo bloqueado = estadoDesdeRevision(estadoRevision);
      if (bloqueado.bloqueaPublicacion()) {
        archivos.guardar(
            new ReferenciaArchivo(
                tenantId,
                archivoId,
                bloqueado,
                mimeEfectivo(tipoMime, saga),
                tamanoEfectivo(tamanoBytes, saga),
                ocurridoEn));
      }
      return;
    }
    if (esNoVeredicto(estadoRevision)) {
      if (saga.estado() != EstadoSagaArchivo.PUBLICADO) {
        confirmarSubida(saga, tenantId, archivoId, tipoMime, tamanoBytes, eventoId, ocurridoEn);
      }
      return;
    }
    EstadoArchivo estado = estadoDesdeRevision(estadoRevision);
    if (estado.bloqueaPublicacion()) {
      cuarentenarSaga(
          saga,
          tenantId,
          eventoId,
          MotivosArchivo.REVISION_NO_LIBERO,
          estado,
          mimeEfectivo(tipoMime, saga),
          tamanoEfectivo(tamanoBytes, saga),
          ocurridoEn);
      return;
    }
    if (saga.estado() == EstadoSagaArchivo.PUBLICADO) {
      return;
    }
    aplicarVeredictoLimpio(saga, tenantId, eventoId, archivoId, tipoMime, tamanoBytes, ocurridoEn);
  }

  void cuarentenarSaga(
      SagaArchivo saga,
      UUID tenantId,
      @Nullable UUID eventoId,
      String motivo,
      EstadoArchivo estadoReferencia,
      @Nullable String mime,
      @Nullable Long tamanoBytes,
      Instant momento) {
    SagaArchivo resuelta = saga.resolverCuarentena(momento, motivo);
    sagas.guardar(resuelta);
    archivos.guardar(
        new ReferenciaArchivo(
            tenantId,
            saga.archivoId(),
            estadoReferencia,
            mime == null ? saga.tipoMime() : mime,
            Long.valueOf(tamanoEfectivo(tamanoBytes, saga)),
            momento));
    cuarentenas.cuarentenar(tenantId, saga.archivoId(), motivo, eventoId, momento);
  }

  private void confirmarSubida(
      SagaArchivo saga,
      UUID tenantId,
      UUID archivoId,
      @Nullable String tipoMime,
      @Nullable Long tamanoBytes,
      UUID eventoId,
      Instant ocurridoEn) {
    if (saga.estado() != EstadoSagaArchivo.ENLACE_EMITIDO) {
      return;
    }
    if (!saga.enlaceVigenteEn(ocurridoEn)) {
      cuarentenarSaga(
          saga,
          tenantId,
          eventoId,
          MotivosArchivo.ENLACE_VENCIDO,
          EstadoArchivo.CUARENTENA,
          mimeEfectivo(tipoMime, saga),
          tamanoEfectivo(tamanoBytes, saga),
          ocurridoEn);
      return;
    }
    SagaArchivo confirmada = saga.conSubida(ocurridoEn, ocurridoEn.plus(plazoVeredicto));
    sagas.guardar(confirmada);
    archivos.guardar(
        new ReferenciaArchivo(
            tenantId,
            archivoId,
            EstadoArchivo.PENDIENTE,
            mimeEfectivo(tipoMime, saga),
            tamanoEfectivo(tamanoBytes, saga),
            ocurridoEn));
    outbox.guardar(
        eventos.comandoAnalizarArchivo(
            tenantId, confirmada, confirmada.intentosAnalisis(), ocurridoEn));
  }

  private void aplicarVeredictoLimpio(
      SagaArchivo saga,
      UUID tenantId,
      UUID eventoId,
      UUID archivoId,
      @Nullable String tipoMime,
      @Nullable Long tamanoBytes,
      Instant ocurridoEn) {
    SagaArchivo trasSubida = saga;
    if (saga.estado() == EstadoSagaArchivo.ENLACE_EMITIDO) {
      if (!saga.enlaceVigenteEn(ocurridoEn)) {
        cuarentenarSaga(
            saga,
            tenantId,
            eventoId,
            MotivosArchivo.ENLACE_VENCIDO,
            EstadoArchivo.CUARENTENA,
            mimeEfectivo(tipoMime, saga),
            tamanoEfectivo(tamanoBytes, saga),
            ocurridoEn);
        return;
      }
      trasSubida = saga.conSubida(ocurridoEn, ocurridoEn.plus(plazoVeredicto));
    }
    archivos.guardar(
        new ReferenciaArchivo(
            tenantId,
            archivoId,
            EstadoArchivo.DISPONIBLE,
            mimeEfectivo(tipoMime, saga),
            tamanoEfectivo(tamanoBytes, saga),
            ocurridoEn));
    SagaArchivo resuelta = trasSubida.resolverLimpio(ocurridoEn);
    sagas.guardar(resuelta);
    publicarLimpio(resuelta, ocurridoEn);
  }

  private void publicarLimpio(SagaArchivo saga, Instant momento) {
    Optional<Contenido> encontrado = contenidos.buscarParaActualizar(saga.contenidoId());
    if (encontrado.isEmpty()) {
      return;
    }
    Contenido actual = encontrado.get();
    if (actual.tipo() != TipoContenido.ARCHIVO || !saga.archivoId().equals(actual.archivoId())) {
      return;
    }
    if (actual.estado() == EstadoContenido.PUBLICADO && actual.ultimaVersion() > 0) {
      return;
    }
    if (acceso.aulaCerrada(actual.aulaId())) {
      return;
    }
    publicador.publicarSiguiente(actual, null, ids.newId(), actual.autorId(), momento);
  }

  private static String mimeEfectivo(@Nullable String mime, SagaArchivo saga) {
    return mime == null || mime.isBlank() ? saga.tipoMime() : mime;
  }

  private static long tamanoEfectivo(@Nullable Long tamano, SagaArchivo saga) {
    return tamano == null || tamano <= 0 ? saga.tamanoBytes() : tamano;
  }

  private static boolean esNoVeredicto(@Nullable String estadoRevision) {
    if (estadoRevision == null || estadoRevision.isBlank()) {
      return true;
    }
    String valor = estadoRevision.trim().toUpperCase(Locale.ROOT);
    return valor.equals("PENDIENTE") || valor.equals("EN_ANALISIS") || valor.equals("EN_REVISION");
  }

  private static EstadoArchivo estadoDesdeRevision(@Nullable String estadoRevision) {
    if (estadoRevision == null || estadoRevision.isBlank()) {
      return EstadoArchivo.DISPONIBLE;
    }
    return switch (estadoRevision.trim().toUpperCase(Locale.ROOT)) {
      case "CUARENTENA" -> EstadoArchivo.CUARENTENA;
      case "RECHAZADO", "RECHAZADA", "INFECTADO" -> EstadoArchivo.RECHAZADO;
      case "ELIMINADO" -> EstadoArchivo.ELIMINADO;
      default -> EstadoArchivo.DISPONIBLE;
    };
  }
}

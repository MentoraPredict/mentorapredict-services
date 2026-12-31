package ec.edu.mentora.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.content.application.port.out.OutboxEvent;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.EstadoSagaArchivo;
import ec.edu.mentora.content.domain.MotivosArchivo;
import ec.edu.mentora.content.domain.SagaArchivo;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.domain.VersionContenido;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.testing.FixedClockProvider;
import ec.edu.mentora.testing.SequentialIdGenerator;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** Upload saga verdicts, deadline retries, quarantine, reconciliation report and reprocess. */
@SuppressWarnings({"NullAway", "checkstyle:VisibilityModifier"})
class SagaArchivoServiceTest {

  private static final UUID TENANT = id(1);
  private static final UUID AULA = id(10);
  private static final UUID UNIDAD = id(20);
  private static final UUID DOCENTE = id(30);
  private static final UUID OTRO_DOCENTE = id(31);
  private static final UUID CONTENIDO = id(100);
  private static final UUID OTRO_CONTENIDO = id(101);
  private static final UUID ARCHIVO = id(200);
  private static final UUID OTRO_ARCHIVO = id(201);
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");
  private static final String HASH = "a".repeat(64);

  private final ContenidoEnMemoria contenidos = new ContenidoEnMemoria();
  private final ArchivosEnMemoria archivos = new ArchivosEnMemoria();
  private final SagasArchivoEnMemoria sagas = new SagasArchivoEnMemoria();
  private final ProyeccionesEnMemoria proyecciones = new ProyeccionesEnMemoria();
  private final CuarentenasEnMemoria cuarentenas = new CuarentenasEnMemoria();
  private final OutboxEnMemoria outbox = new OutboxEnMemoria();
  private final VersionesEnMemoria versiones = new VersionesEnMemoria();
  private final FixedClockProvider reloj = new FixedClockProvider(AHORA);
  private final SequentialIdGenerator ids = new SequentialIdGenerator();
  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final MetricasArchivos metricas = new MetricasArchivos(registry);
  private final AccesoContenido acceso = new AccesoContenido(proyecciones, archivos);
  private final EventosContenido eventos = new EventosContenido(ids);
  private final CacheContenidoEnMemoria cache = new CacheContenidoEnMemoria();
  private final CacheContenidoAplicacion cacheContenido =
      new CacheContenidoAplicacion(
          contenidos, cache, new MetricasCacheContenido(new SimpleMeterRegistry()));
  private final CuarentenaService cuarentenasService =
      new CuarentenaService(
          contenidos, cuarentenas, outbox, eventos, metricas, ids, cacheContenido);
  private final PublicadorContenido publicador =
      new PublicadorContenido(contenidos, versiones, outbox, eventos, acceso, cacheContenido);
  private final SagaArchivoService sagasService =
      new SagaArchivoService(
          contenidos,
          archivos,
          sagas,
          cuarentenasService,
          outbox,
          eventos,
          acceso,
          publicador,
          reloj,
          ids,
          1,
          Duration.ofMinutes(10));
  private final EnlaceSubidaService enlaces =
      new EnlaceSubidaService(
          contenidos,
          archivos,
          sagas,
          new FirmadorEnlacesFalso(),
          acceso,
          reloj,
          ids,
          Duration.ofMinutes(5),
          Duration.ofMinutes(10));
  private final Actor docente = new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));

  @BeforeEach
  void preparar() {
    proyecciones.aulaConTitular(AULA, DOCENTE);
    contenidos.crear(archivo(CONTENIDO, ARCHIVO));
  }

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void confirmingTheUploadStartsTheAnalysisAndACleanVerdictPublishesOnce() {
    SagaArchivo saga = emitirEnlace(CONTENIDO, ARCHIVO);
    sagasService.procesarSubida(
        id(900), TENANT, ARCHIVO, "application/pdf", 2048L, "PENDIENTE", AHORA);

    SagaArchivo enAnalisis = sagas.buscar(saga.id()).orElseThrow();
    assertThat(enAnalisis.estado()).isEqualTo(EstadoSagaArchivo.EN_ANALISIS);
    assertThat(enAnalisis.intentosAnalisis()).isEqualTo(1);
    assertThat(enAnalisis.analisisSolicitadoEn()).isEqualTo(AHORA);
    assertThat(enAnalisis.plazoVeredictoEn()).isEqualTo(AHORA.plusSeconds(600));
    assertThat(archivos.buscar(ARCHIVO).orElseThrow().estado()).isEqualTo(EstadoArchivo.PENDIENTE);
    assertThat(outbox.eventos).hasSize(1);
    afirmaComando(outbox.eventos.get(0), 1, AHORA);
    assertThat(contenidos.buscar(CONTENIDO).orElseThrow().estado())
        .isEqualTo(EstadoContenido.BORRADOR);

    sagasService.procesarSubida(
        id(901), TENANT, ARCHIVO, "application/pdf", 2048L, "LIMPIO", AHORA.plusSeconds(20));

    afirmaPublicado(saga.id(), AHORA.plusSeconds(20));
    List<OutboxEvent> eventos = outbox.eventos;
    assertThat(eventos).hasSize(2);
    assertThat(eventos.get(1).tipo()).isEqualTo("ContenidoPublicado");
    assertThat(eventos.get(1).topico()).isEqualTo("mp.cnt.contenido.v1");
    assertThat(eventos.get(1).agregadoId()).isEqualTo(CONTENIDO);
    assertThat(versiones.buscar(CONTENIDO, 1)).isPresent();

    sagasService.procesarSubida(
        id(902), TENANT, ARCHIVO, "application/pdf", 2048L, "LIMPIO", AHORA.plusSeconds(30));
    sagasService.procesarSubida(
        id(903), TENANT, ARCHIVO, "application/pdf", 2048L, null, AHORA.plusSeconds(31));
    assertThat(versiones.guardadas).isEqualTo(1);
    assertThat(outbox.eventos).hasSize(2);
  }

  @Test
  void anInfectedVerdictQuarantinesAndNeverPublishesEvenIfACleanReplayArrives() {
    SagaArchivo saga = emitirYConfirmar();
    sagasService.procesarSubida(
        id(901), TENANT, ARCHIVO, "application/pdf", 2048L, "INFECTADO", AHORA.plusSeconds(30));

    afirmaCuarentena(saga.id(), MotivosArchivo.REVISION_NO_LIBERO, EstadoArchivo.RECHAZADO);
    assertThat(cuarentenas.guardadas).hasSize(1);
    assertThat(cuarentenas.guardadas.get(0).motivo()).isEqualTo(MotivosArchivo.REVISION_NO_LIBERO);
    assertThat(metricas.enCuarentena()).isEqualTo(1);
    assertThat(registry.get(MetricasArchivos.ARCHIVOS_EN_CUARENTENA).gauge().value())
        .isEqualTo(1.0);

    sagasService.procesarSubida(
        id(902), TENANT, ARCHIVO, "application/pdf", 2048L, "LIMPIO", AHORA.plusSeconds(40));
    sagasService.procesarSubida(
        id(903), TENANT, ARCHIVO, "application/pdf", 2048L, "CUARENTENA", AHORA.plusSeconds(50));
    assertThat(versiones.guardadas).isZero();
    assertThat(metricas.enCuarentena()).isEqualTo(1);
    assertThat(outbox.eventos)
        .extracting(OutboxEvent::tipo)
        .containsExactly("CMD-FIL-AnalizarArchivo", "ContenidoEnCuarentena");
  }

  @Test
  void anEliminatedFileQuarantinesItsContentWithTheGivenReason() {
    SagaArchivo saga = emitirYConfirmar();
    sagasService.procesarEliminacion(
        id(901), TENANT, ARCHIVO, "El docente retiro el archivo", AHORA.plusSeconds(30));

    afirmaCuarentena(saga.id(), "El docente retiro el archivo", EstadoArchivo.ELIMINADO);
    assertThat(outbox.eventos.get(1).datos())
        .containsEntry("motivo", "El docente retiro el archivo");
    assertThat(outbox.eventos).extracting(OutboxEvent::tipo).doesNotContain("ContenidoPublicado");

    sagasService.procesarEliminacion(
        id(902), TENANT, ARCHIVO, "Otro motivo", AHORA.plusSeconds(40));
    assertThat(cuarentenas.guardadas).hasSize(1);
    assertThat(outbox.eventos).hasSize(2);
  }

  @Test
  void aMissingVerdictRetriesAnalysisOnceAndThenQuarantines() {
    SagaArchivo saga = emitirYConfirmar();
    Instant primerPlazo = AHORA.plusSeconds(600);
    reloj.set(primerPlazo);

    assertThat(sagasService.procesarVencimientos()).isEqualTo(1);

    SagaArchivo reintentada = sagas.buscar(saga.id()).orElseThrow();
    assertThat(reintentada.estado()).isEqualTo(EstadoSagaArchivo.EN_ANALISIS);
    assertThat(reintentada.intentosAnalisis()).isEqualTo(2);
    assertThat(reintentada.analisisSolicitadoEn()).isEqualTo(primerPlazo);
    assertThat(reintentada.plazoVeredictoEn()).isEqualTo(primerPlazo.plusSeconds(600));
    assertThat(outbox.eventos).hasSize(2);
    afirmaComando(outbox.eventos.get(1), 2, primerPlazo);
    assertThat(contenidos.buscar(CONTENIDO).orElseThrow().estado())
        .isEqualTo(EstadoContenido.BORRADOR);

    reloj.set(primerPlazo.plusSeconds(599));
    assertThat(sagasService.procesarVencimientos()).isZero();
    reloj.set(primerPlazo.plusSeconds(600));
    assertThat(sagasService.procesarVencimientos()).isEqualTo(1);

    afirmaCuarentena(saga.id(), MotivosArchivo.VEREDICTO_VENCIDO, EstadoArchivo.CUARENTENA);
    assertThat(outbox.eventos)
        .extracting(OutboxEvent::tipo)
        .containsExactly(
            "CMD-FIL-AnalizarArchivo", "CMD-FIL-AnalizarArchivo", "ContenidoEnCuarentena");
    assertThat(versiones.guardadas).isZero();
  }

  @Test
  void anExpiredLinkIsQuarantinedWhenTheUploadArrivesOrWhenTheJobRuns() {
    SagaArchivo primera = emitirEnlace(CONTENIDO, ARCHIVO);
    sagasService.procesarSubida(
        id(900), TENANT, ARCHIVO, "application/pdf", 2048L, "PENDIENTE", primera.enlaceExpiraEn());

    afirmaCuarentena(primera.id(), MotivosArchivo.ENLACE_VENCIDO, EstadoArchivo.CUARENTENA);
    assertThat(outbox.eventos)
        .extracting(OutboxEvent::tipo)
        .containsExactly("ContenidoEnCuarentena");

    SagaArchivo segundo = emitirEnlace(OTRO_CONTENIDO, OTRO_ARCHIVO);
    reloj.set(segundo.enlaceExpiraEn());
    assertThat(sagasService.procesarVencimientos()).isEqualTo(1);
    assertThat(sagas.buscar(segundo.id()).orElseThrow().estado())
        .isEqualTo(EstadoSagaArchivo.EN_CUARENTENA);
    assertThat(outbox.eventos).hasSize(2);
  }

  @Test
  void aCleanVerdictWithoutPriorConfirmationAutoConfirmsAndPublishesWithoutACommand() {
    SagaArchivo saga = emitirEnlace(CONTENIDO, ARCHIVO);
    sagasService.procesarSubida(
        id(900), TENANT, ARCHIVO, "application/pdf", 2048L, "LIMPIO", AHORA.plusSeconds(10));

    afirmaPublicado(saga.id(), AHORA.plusSeconds(10));
    assertThat(sagas.buscar(saga.id()).orElseThrow().enlaceUsadoEn())
        .isEqualTo(AHORA.plusSeconds(10));
    assertThat(outbox.eventos).extracting(OutboxEvent::tipo).containsExactly("ContenidoPublicado");
  }

  @Test
  void aCleanVerdictDoesNotPublishIntoAClosedClassroom() {
    SagaArchivo saga = emitirEnlace(CONTENIDO, ARCHIVO);
    proyecciones.marcarAulaCerrada(AULA, AHORA);

    sagasService.procesarSubida(
        id(900), TENANT, ARCHIVO, "application/pdf", 2048L, "LIMPIO", AHORA.plusSeconds(10));

    assertThat(sagas.buscar(saga.id()).orElseThrow().estado())
        .isEqualTo(EstadoSagaArchivo.PUBLICADO);
    assertThat(archivos.buscar(ARCHIVO).orElseThrow().estado()).isEqualTo(EstadoArchivo.DISPONIBLE);
    assertThat(contenidos.buscar(CONTENIDO).orElseThrow().estado())
        .isEqualTo(EstadoContenido.BORRADOR);
    assertThat(versiones.guardadas).isZero();
    assertThat(outbox.eventos).isEmpty();
  }

  @Test
  void theReportListsOnlyOpenSagasOfOwnedContentsAndReprocessSendsAnotherRequest() {
    SagaArchivo abierta = emitirYConfirmar();
    SagaArchivo emitida = emitirEnlace(OTRO_CONTENIDO, OTRO_ARCHIVO);

    assertThat(sagasService.listarPendientes(docente))
        .extracting(SagaArchivo::id)
        .containsExactlyInAnyOrder(abierta.id(), emitida.id());

    Actor otro = new Actor(OTRO_DOCENTE, TENANT, Set.of(Rol.DOCENTE));
    assertThat(sagasService.listarPendientes(otro)).isEmpty();
    Actor estudiante = new Actor(id(32), TENANT, Set.of(Rol.ESTUDIANTE));
    assertThatThrownBy(() -> sagasService.listarPendientes(estudiante))
        .isInstanceOf(AccessDeniedException.class);

    reloj.set(AHORA.plusSeconds(30));
    SagaArchivo reintentada = sagasService.reprocesar(abierta.id(), docente);
    assertThat(reintentada.estado()).isEqualTo(EstadoSagaArchivo.EN_ANALISIS);
    assertThat(reintentada.intentosAnalisis()).isEqualTo(2);
    assertThat(outbox.eventos.get(outbox.eventos.size() - 1).tipo())
        .isEqualTo("CMD-FIL-AnalizarArchivo");
    assertThat(outbox.eventos.get(outbox.eventos.size() - 1).datos()).containsEntry("intento", 2);
  }

  @Test
  void reprocessRejectsForeignMissingAndNonAnalysingSagas() {
    SagaArchivo emitida = emitirEnlace(CONTENIDO, ARCHIVO);
    Actor otro = new Actor(OTRO_DOCENTE, TENANT, Set.of(Rol.DOCENTE));

    assertThatThrownBy(() -> sagasService.reprocesar(emitida.id(), docente))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-SAGA-SIN-SUBIDA"));
    assertThatThrownBy(() -> sagasService.reprocesar(emitida.id(), otro))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> sagasService.reprocesar(id(999), docente))
        .isInstanceOfSatisfying(
            NotFoundException.class, error -> assertThat(error.code()).isEqualTo("CNT-SAGA-404"));

    sagasService.procesarSubida(
        id(900), TENANT, ARCHIVO, "application/pdf", 2048L, "INFECTADO", AHORA.plusSeconds(10));
    assertThatThrownBy(() -> sagasService.reprocesar(emitida.id(), docente))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-SAGA-RESUELTA"));
  }

  private SagaArchivo emitirEnlace(UUID contenidoId, UUID archivoId) {
    if (!contenidos.buscar(contenidoId).isPresent()) {
      contenidos.crear(archivo(contenidoId, archivoId));
    }
    return enlaces
        .emitir(contenidoId, new EmitirEnlaceSubidaCommand("application/pdf", 2048L, HASH), docente)
        .saga();
  }

  private SagaArchivo emitirYConfirmar() {
    SagaArchivo saga = emitirEnlace(CONTENIDO, ARCHIVO);
    sagasService.procesarSubida(
        id(900), TENANT, ARCHIVO, "application/pdf", 2048L, "EN_ANALISIS", AHORA);
    return saga;
  }

  private void afirmaPublicado(UUID sagaId, Instant momento) {
    SagaArchivo saga = sagas.buscar(sagaId).orElseThrow();
    assertThat(saga.estado()).isEqualTo(EstadoSagaArchivo.PUBLICADO);
    assertThat(saga.resueltaEn()).isEqualTo(momento);
    assertThat(archivos.buscar(ARCHIVO).orElseThrow().estado()).isEqualTo(EstadoArchivo.DISPONIBLE);
    Contenido contenido = contenidos.buscar(CONTENIDO).orElseThrow();
    assertThat(contenido.estado()).isEqualTo(EstadoContenido.PUBLICADO);
    assertThat(contenido.ultimaVersion()).isEqualTo(1);
    VersionContenido version = versiones.buscar(CONTENIDO, 1).orElseThrow();
    assertThat(version.archivoId()).isEqualTo(ARCHIVO);
  }

  private void afirmaCuarentena(UUID sagaId, String motivo, EstadoArchivo estadoReferencia) {
    SagaArchivo saga = sagas.buscar(sagaId).orElseThrow();
    assertThat(saga.estado()).isEqualTo(EstadoSagaArchivo.EN_CUARENTENA);
    assertThat(saga.motivoCierre()).isEqualTo(motivo);
    assertThat(archivos.buscar(saga.archivoId()).orElseThrow().estado())
        .isEqualTo(estadoReferencia);
    Contenido contenido = contenidos.buscar(saga.contenidoId()).orElseThrow();
    assertThat(contenido.estado()).isEqualTo(EstadoContenido.EN_CUARENTENA);
    assertThat(versiones.guardadas).isZero();
    assertThat(outbox.eventos).extracting(OutboxEvent::tipo).doesNotContain("ContenidoPublicado");
    assertThat(outbox.eventos.get(outbox.eventos.size() - 1).tipo())
        .isEqualTo("ContenidoEnCuarentena");
  }

  private static void afirmaComando(OutboxEvent evento, int intento, Instant momento) {
    assertThat(evento.tipo()).isEqualTo("CMD-FIL-AnalizarArchivo");
    assertThat(evento.topico()).isEqualTo("mp.fil.cmd.v1");
    assertThat(evento.agregadoTipo()).isEqualTo("Archivo");
    assertThat(evento.agregadoId()).isEqualTo(ARCHIVO);
    assertThat(evento.ocurridoEn()).isEqualTo(momento);
    assertThat(evento.datos())
        .containsEntry("archivoId", ARCHIVO)
        .containsEntry("contenidoId", CONTENIDO)
        .containsEntry("tipoMime", "application/pdf")
        .containsEntry("tamanoBytes", 2048L)
        .containsEntry("hashSha256", HASH)
        .containsEntry("intento", intento)
        .containsEntry("solicitadoEn", momento.toEpochMilli());
  }

  private static Contenido archivo(UUID contenidoId, UUID archivoId) {
    return Contenido.nuevo(
        contenidoId,
        TENANT,
        AULA,
        UNIDAD,
        "Material",
        null,
        TipoContenido.ARCHIVO,
        null,
        null,
        archivoId,
        DOCENTE,
        AHORA.minusSeconds(60));
  }

  private static UUID id(int suffix) {
    return UUID.fromString("0190f2b4-0000-7000-8000-%012d".formatted(suffix));
  }
}

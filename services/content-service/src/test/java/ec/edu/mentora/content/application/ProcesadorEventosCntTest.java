package ec.edu.mentora.content.application;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.content.application.port.out.OutboxEvent;
import ec.edu.mentora.content.domain.AulaProyectada;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.Cuarentena;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.ReferenciaArchivo;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.domain.UnidadProyectada;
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

/** Projections of AUL and FIL and the quarantine of content whose file stops being released. */
@SuppressWarnings("NullAway")
class ProcesadorEventosCntTest {

  private static final UUID TENANT = id(1);
  private static final UUID AULA = id(10);
  private static final UUID UNIDAD = id(20);
  private static final UUID DOCENTE = id(30);
  private static final UUID ESTUDIANTE = id(32);
  private static final UUID ARCHIVO = id(40);
  private static final UUID OTRO_ARCHIVO = id(41);
  private static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:05:00Z");

  private final InboxEnMemoria inbox = new InboxEnMemoria();
  private final ProyeccionesEnMemoria proyecciones = new ProyeccionesEnMemoria();
  private final ArchivosEnMemoria archivos = new ArchivosEnMemoria();
  private final ContenidoEnMemoria contenidos = new ContenidoEnMemoria();
  private final CuarentenasEnMemoria cuarentenas = new CuarentenasEnMemoria();
  private final OutboxEnMemoria outbox = new OutboxEnMemoria();
  private final SagasArchivoEnMemoria sagas = new SagasArchivoEnMemoria();
  private final VersionesEnMemoria versiones = new VersionesEnMemoria();
  private final SequentialIdGenerator ids = new SequentialIdGenerator();
  private final AccesoContenido acceso = new AccesoContenido(proyecciones, archivos);
  private final EventosContenido eventos = new EventosContenido(ids);
  private final CacheContenidoEnMemoria cache = new CacheContenidoEnMemoria();
  private final CacheContenidoAplicacion cacheContenido =
      new CacheContenidoAplicacion(
          contenidos, cache, new MetricasCacheContenido(new SimpleMeterRegistry()));
  private final CuarentenaService cuarentenaService =
      new CuarentenaService(
          contenidos,
          cuarentenas,
          outbox,
          eventos,
          new MetricasArchivos(new SimpleMeterRegistry()),
          ids,
          cacheContenido);
  private final SagaArchivoService sagaService =
      new SagaArchivoService(
          contenidos,
          archivos,
          sagas,
          cuarentenaService,
          outbox,
          eventos,
          acceso,
          new PublicadorContenido(contenidos, versiones, outbox, eventos, acceso, cacheContenido),
          new FixedClockProvider(AHORA),
          ids,
          1,
          Duration.ofMinutes(10));
  private final ProcesadorEventosCnt procesador =
      new ProcesadorEventosCnt(inbox, proyecciones, sagaService);
  private final ContenidoService contenidosService =
      new ContenidoService(
          contenidos,
          new IdempotenciaEnMemoria(),
          acceso,
          new FixedClockProvider(AHORA),
          ids,
          cacheContenido);

  @BeforeEach
  void preparar() {
    TenantContext.clear();
  }

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void publishedUnitsAndClassroomsAreProjectedOncePerEventId() {
    UUID eventoUnidad = id(901);
    procesador.procesarUnidadPublicada(eventoUnidad, TENANT, UNIDAD, AULA, "Unidad 1", 2, ANTES);

    UnidadProyectada unidad = proyecciones.buscarUnidad(UNIDAD).orElseThrow();
    assertThat(unidad.aulaId()).isEqualTo(AULA);
    assertThat(unidad.titulo()).isEqualTo("Unidad 1");
    assertThat(unidad.orden()).isEqualTo(2);
    assertThat(unidad.publicadaEn()).isEqualTo(ANTES);

    procesador.procesarUnidadPublicada(
        eventoUnidad, TENANT, UNIDAD, AULA, "Cambio ignorado", 9, AHORA);
    assertThat(proyecciones.buscarUnidad(UNIDAD).orElseThrow().titulo()).isEqualTo("Unidad 1");
    assertThat(proyecciones.buscarUnidad(UNIDAD).orElseThrow().orden()).isEqualTo(2);

    UUID eventoAula = id(902);
    procesador.procesarAulaCreada(eventoAula, TENANT, AULA, DOCENTE, "Matematicas", "ACTIVA");

    assertThat(proyecciones.buscarAula(AULA).orElseThrow().docenteId()).isEqualTo(DOCENTE);
    assertThat(proyecciones.buscarAula(AULA).orElseThrow().nombre()).isEqualTo("Matematicas");
    assertThat(proyecciones.buscarAula(AULA).orElseThrow().estado()).isEqualTo("ACTIVA");

    procesador.procesarAulaCreada(eventoAula, TENANT, AULA, DOCENTE, "Otro", "ARCHIVADA");
    assertThat(proyecciones.buscarAula(AULA).orElseThrow().nombre()).isEqualTo("Matematicas");
    assertThat(proyecciones.buscarAula(AULA).orElseThrow().estado()).isEqualTo("ACTIVA");
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void aClosedClassroomIsProjectedOncePerEventId() {
    procesador.procesarAulaCreada(id(910), TENANT, AULA, DOCENTE, "Matematicas", "ACTIVA");
    UUID eventoCierre = id(911);

    procesador.procesarAulaCerrada(eventoCierre, TENANT, AULA, AHORA);

    AulaProyectada aula = proyecciones.buscarAula(AULA).orElseThrow();
    assertThat(aula.estaCerrada()).isTrue();
    assertThat(aula.estado()).isEqualTo("ARCHIVADA");
    assertThat(aula.docenteId()).isEqualTo(DOCENTE);
    assertThat(aula.nombre()).isEqualTo("Matematicas");

    procesador.procesarAulaCerrada(eventoCierre, TENANT, AULA, AHORA.plusSeconds(5));
    assertThat(proyecciones.buscarAula(AULA).orElseThrow()).isEqualTo(aula);
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void aReleasedFileIsProjectedAndItsPublishedContentStaysPublicado() {
    UUID contenidoId = id(101);
    contenidos.crear(publicadoArchivo(contenidoId, ARCHIVO));
    UUID evento = id(903);

    procesador.procesarArchivoSubido(
        evento, TENANT, ARCHIVO, "application/pdf", 2048L, null, ANTES);

    ReferenciaArchivo referencia = archivos.buscar(ARCHIVO).orElseThrow();
    assertThat(referencia.estado()).isEqualTo(EstadoArchivo.DISPONIBLE);
    assertThat(referencia.tipoMime()).isEqualTo("application/pdf");
    assertThat(referencia.tamanoBytes()).isEqualTo(2048L);
    assertThat(contenidos.buscar(contenidoId).orElseThrow().estado())
        .isEqualTo(EstadoContenido.PUBLICADO);
    assertThat(cuarentenas.guardadas).isEmpty();
    assertThat(outbox.eventos).isEmpty();

    procesador.procesarArchivoSubido(evento, TENANT, ARCHIVO, null, null, "CUARENTENA", AHORA);
    assertThat(archivos.buscar(ARCHIVO).orElseThrow().estado()).isEqualTo(EstadoArchivo.DISPONIBLE);

    procesador.procesarArchivoSubido(
        id(904), TENANT, OTRO_ARCHIVO, "image/png", 10L, "LIMPIO", AHORA);
    assertThat(archivos.buscar(OTRO_ARCHIVO).orElseThrow().estado())
        .isEqualTo(EstadoArchivo.DISPONIBLE);
  }

  @Test
  void aQuarantinedRevisionMovesReferencedContentsToQuarantineAndHidesThem() {
    UUID publicadoId = id(102);
    UUID borradorId = id(103);
    UUID ajenoId = id(104);
    contenidos.crear(publicadoArchivo(publicadoId, ARCHIVO));
    contenidos.crear(borradorArchivo(borradorId, ARCHIVO));
    contenidos.crear(publicadoArchivo(ajenoId, OTRO_ARCHIVO));
    archivos.conEstado(TENANT, ARCHIVO, EstadoArchivo.DISPONIBLE, ANTES);
    archivos.conEstado(TENANT, OTRO_ARCHIVO, EstadoArchivo.DISPONIBLE, ANTES);
    long versionPublicadoAntes = contenidos.buscar(publicadoId).orElseThrow().version();
    UUID evento = id(905);

    procesador.procesarArchivoSubido(
        evento, TENANT, ARCHIVO, "application/pdf", 2048L, "CUARENTENA", AHORA);

    assertThat(archivos.buscar(ARCHIVO).orElseThrow().estado()).isEqualTo(EstadoArchivo.CUARENTENA);
    assertThat(contenidos.buscar(publicadoId).orElseThrow().estado())
        .isEqualTo(EstadoContenido.EN_CUARENTENA);
    assertThat(contenidos.buscar(borradorId).orElseThrow().estado())
        .isEqualTo(EstadoContenido.EN_CUARENTENA);
    assertThat(contenidos.buscar(publicadoId).orElseThrow().version())
        .isEqualTo(versionPublicadoAntes + 1);
    assertThat(contenidos.buscar(ajenoId).orElseThrow().estado())
        .isEqualTo(EstadoContenido.PUBLICADO);
    assertCuarentenaYEventos(publicadoId, borradorId, evento);

    Actor estudiante = new Actor(ESTUDIANTE, TENANT, Set.of(Rol.ESTUDIANTE));
    List<Contenido> visibles = contenidosService.listar(null, null, null, null, estudiante);
    assertThat(visibles).extracting(Contenido::id).containsExactly(ajenoId);
  }

  @Test
  void replaysAndLaterFileRevisionsDoNotDuplicateQuarantineOrEvents() {
    UUID publicadoId = id(102);
    UUID borradorId = id(103);
    contenidos.crear(publicadoArchivo(publicadoId, ARCHIVO));
    contenidos.crear(borradorArchivo(borradorId, ARCHIVO));
    long versionBorradorAntes = contenidos.buscar(borradorId).orElseThrow().version();
    UUID evento = id(905);
    procesador.procesarArchivoSubido(evento, TENANT, ARCHIVO, null, null, "CUARENTENA", AHORA);

    procesador.procesarArchivoSubido(
        evento, TENANT, ARCHIVO, null, null, "DISPONIBLE", AHORA.plusSeconds(5));
    assertThat(archivos.buscar(ARCHIVO).orElseThrow().estado()).isEqualTo(EstadoArchivo.CUARENTENA);
    assertThat(cuarentenas.guardadas).hasSize(2);
    assertThat(outbox.eventos).hasSize(2);

    procesador.procesarArchivoSubido(
        id(906), TENANT, ARCHIVO, null, null, "RECHAZADO", AHORA.plusSeconds(10));
    assertThat(archivos.buscar(ARCHIVO).orElseThrow().estado()).isEqualTo(EstadoArchivo.RECHAZADO);
    assertThat(cuarentenas.guardadas).hasSize(2);
    assertThat(outbox.eventos).hasSize(2);
    assertThat(contenidos.buscar(borradorId).orElseThrow().version())
        .isEqualTo(versionBorradorAntes + 1);
  }

  private void assertCuarentenaYEventos(UUID publicadoId, UUID borradorId, UUID evento) {
    assertThat(cuarentenas.guardadas).hasSize(2);
    for (Cuarentena cuarentena : cuarentenas.guardadas) {
      assertThat(cuarentena.archivoId()).isEqualTo(ARCHIVO);
      assertThat(cuarentena.motivo()).isEqualTo("The antivirus revision did not release the file");
      assertThat(cuarentena.origenEventoId()).isEqualTo(evento);
      assertThat(cuarentena.creadaEn()).isEqualTo(AHORA);
      assertThat(cuarentena.tenantId()).isEqualTo(TENANT);
    }
    assertThat(outbox.eventos).hasSize(2);
    OutboxEvent primero = outbox.eventos.get(0);
    assertThat(primero.tipo()).isEqualTo("ContenidoEnCuarentena");
    assertThat(primero.topico()).isEqualTo("mp.cnt.contenido.v1");
    assertThat(primero.agregadoId()).isEqualTo(publicadoId);
    assertThat(primero.ocurridoEn()).isEqualTo(AHORA);
    assertThat(primero.datos())
        .containsEntry("contenidoId", publicadoId)
        .containsEntry("aulaId", AULA)
        .containsEntry("archivoId", ARCHIVO)
        .containsEntry("motivo", "The antivirus revision did not release the file")
        .containsEntry("puestoEnCuarentenaEn", AHORA.toEpochMilli());
    assertThat(outbox.eventos.get(1).agregadoId()).isEqualTo(borradorId);
  }

  @Test
  void aRejectedRevisionAlsoQuarantinesTheContentsThatReferenceTheFile() {
    UUID contenidoId = id(105);
    contenidos.crear(publicadoArchivo(contenidoId, ARCHIVO));

    procesador.procesarArchivoSubido(
        id(907), TENANT, ARCHIVO, "application/pdf", 10L, "RECHAZADO", AHORA);

    assertThat(archivos.buscar(ARCHIVO).orElseThrow().estado()).isEqualTo(EstadoArchivo.RECHAZADO);
    assertThat(contenidos.buscar(contenidoId).orElseThrow().estado())
        .isEqualTo(EstadoContenido.EN_CUARENTENA);
    assertThat(cuarentenas.guardadas).hasSize(1);
    assertThat(outbox.eventos).hasSize(1);
    assertThat(outbox.eventos.get(0).tipo()).isEqualTo("ContenidoEnCuarentena");
  }

  @Test
  void aRemovedFileIsMarkedEliminadoAndQuarantinesItsContentsWithTheGivenReason() {
    UUID contenidoId = id(106);
    contenidos.crear(publicadoArchivo(contenidoId, ARCHIVO));
    archivos.guardar(
        new ReferenciaArchivo(
            TENANT, ARCHIVO, EstadoArchivo.DISPONIBLE, "application/pdf", 100L, ANTES));

    procesador.procesarArchivoEliminado(
        id(908), TENANT, ARCHIVO, "El docente retiro el archivo", AHORA);

    ReferenciaArchivo eliminada = archivos.buscar(ARCHIVO).orElseThrow();
    assertThat(eliminada.estado()).isEqualTo(EstadoArchivo.ELIMINADO);
    assertThat(eliminada.tipoMime()).isEqualTo("application/pdf");
    assertThat(eliminada.tamanoBytes()).isEqualTo(100L);
    assertThat(contenidos.buscar(contenidoId).orElseThrow().estado())
        .isEqualTo(EstadoContenido.EN_CUARENTENA);
    assertThat(cuarentenas.guardadas).hasSize(1);
    assertThat(cuarentenas.guardadas.get(0).motivo()).isEqualTo("El docente retiro el archivo");
    assertThat(outbox.eventos).hasSize(1);
    assertThat(outbox.eventos.get(0).datos())
        .containsEntry("motivo", "El docente retiro el archivo");

    procesador.procesarArchivoEliminado(id(909), TENANT, ARCHIVO, "Otro motivo", AHORA);
    assertThat(cuarentenas.guardadas).hasSize(1);
    assertThat(outbox.eventos).hasSize(1);
  }

  @Test
  void removalWithoutReasonUsesADefaultAndLongReasonsAreCapped() {
    UUID primeroId = id(107);
    contenidos.crear(publicadoArchivo(primeroId, ARCHIVO));

    procesador.procesarArchivoEliminado(id(910), TENANT, ARCHIVO, "x".repeat(600), AHORA);

    assertThat(cuarentenas.guardadas.get(0).motivo()).hasSize(500);
    assertThat(archivos.buscar(ARCHIVO).orElseThrow().tipoMime()).isNull();

    UUID segundoId = id(108);
    contenidos.crear(publicadoArchivo(segundoId, OTRO_ARCHIVO));
    procesador.procesarArchivoEliminado(id(911), TENANT, OTRO_ARCHIVO, null, AHORA);

    assertThat(archivos.buscar(OTRO_ARCHIVO).orElseThrow().estado())
        .isEqualTo(EstadoArchivo.ELIMINADO);
    assertThat(cuarentenas.guardadas.get(1).motivo())
        .isEqualTo("The file was removed by file-service");
    assertThat(contenidos.buscar(segundoId).orElseThrow().estado())
        .isEqualTo(EstadoContenido.EN_CUARENTENA);
    assertThat(outbox.eventos).hasSize(2);
  }

  private static Contenido publicadoArchivo(UUID id, UUID archivoId) {
    return Contenido.nuevo(
            id,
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
            ANTES)
        .enviarARevision(ANTES)
        .publicar(1, ANTES);
  }

  private static Contenido borradorArchivo(UUID id, UUID archivoId) {
    return Contenido.nuevo(
        id,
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
        ANTES);
  }

  private static UUID id(int suffix) {
    return UUID.fromString("0190f2b4-0000-7000-8000-%012d".formatted(suffix));
  }
}

package ec.edu.mentora.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.content.application.port.out.OutboxEvent;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.HuellaContenido;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.domain.VersionContenido;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.testing.FixedClockProvider;
import ec.edu.mentora.testing.SequentialIdGenerator;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** Publication of immutable versions, quarantine gate, idempotency and visibility of history. */
@SuppressWarnings("NullAway")
class VersionContenidoServiceTest {

  private static final UUID TENANT = id(1);
  private static final UUID AULA = id(10);
  private static final UUID UNIDAD = id(20);
  private static final UUID DOCENTE = id(30);
  private static final UUID OTRO_DOCENTE = id(31);
  private static final UUID ESTUDIANTE = id(32);
  private static final UUID ADMINISTRADOR = id(33);
  private static final UUID ARCHIVO = id(40);
  private static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:05:00Z");

  private final ContenidoEnMemoria contenidos = new ContenidoEnMemoria();
  private final VersionesEnMemoria versiones = new VersionesEnMemoria();
  private final IdempotenciaEnMemoria idempotencia = new IdempotenciaEnMemoria();
  private final OutboxEnMemoria outbox = new OutboxEnMemoria();
  private final ProyeccionesEnMemoria proyecciones = new ProyeccionesEnMemoria();
  private final ArchivosEnMemoria archivos = new ArchivosEnMemoria();
  private final FixedClockProvider reloj = new FixedClockProvider(ANTES);
  private final SequentialIdGenerator ids = new SequentialIdGenerator();
  private final AccesoContenido acceso = new AccesoContenido(proyecciones, archivos);
  private final EventosContenido eventos = new EventosContenido(ids);
  private final CacheContenidoEnMemoria cache = new CacheContenidoEnMemoria();
  private final CacheContenidoAplicacion cacheContenido =
      new CacheContenidoAplicacion(
          contenidos, cache, new MetricasCacheContenido(new SimpleMeterRegistry()));
  private final PublicadorContenido publicador =
      new PublicadorContenido(contenidos, versiones, outbox, eventos, acceso, cacheContenido);
  private final VersionContenidoService servicio =
      new VersionContenidoService(
          contenidos, versiones, idempotencia, publicador, acceso, reloj, ids);

  @BeforeEach
  void preparar() {
    proyecciones.aulaConTitular(AULA, DOCENTE);
    proyecciones.unidadEnAula(UNIDAD, AULA, ANTES);
  }

  @Test
  void theFirstPublicationMovesToPublicadoAndEmitsContenidoPublicado() {
    UUID contenidoId = id(101);
    contenidos.crear(borrador(contenidoId, TipoContenido.TEXTO, null));

    ResultadoVersion resultado = servicio.publicar(contenidoId, null, "pub-1", 0, docente());

    assertThat(resultado.creada()).isTrue();
    VersionContenido version = resultado.version();
    assertThat(version.numero()).isEqualTo(1);
    assertThat(version.contenidoId()).isEqualTo(contenidoId);
    assertThat(version.titulo()).isEqualTo("Titulo del contenido");
    assertThat(version.descripcion()).isEqualTo("Descripcion");
    assertThat(version.contenidoTexto()).isEqualTo("Texto original");
    assertThat(version.publicadoPor()).isEqualTo(DOCENTE);
    assertThat(version.publicadoEn()).isEqualTo(ANTES);
    assertThat(version.hashContenido())
        .isEqualTo(
            HuellaContenido.calcular(
                null,
                TipoContenido.TEXTO,
                "Texto original",
                "Descripcion",
                "Titulo del contenido",
                null));

    Contenido guardado = contenidos.buscar(contenidoId).orElseThrow();
    assertThat(guardado.estado()).isEqualTo(EstadoContenido.PUBLICADO);
    assertThat(guardado.ultimaVersion()).isEqualTo(1);
    assertThat(versiones.listar(contenidoId)).containsExactly(version);

    assertThat(outbox.eventos).hasSize(1);
    assertEventoPublicado(outbox.eventos.get(0), contenidoId);
  }

  @Test
  void publishingAgainAppendsVersionTwoWithoutOverwritingVersionOne() {
    UUID contenidoId = id(102);
    contenidos.crear(borrador(contenidoId, TipoContenido.TEXTO, null));
    ResultadoVersion primera = servicio.publicar(contenidoId, null, "pub-1", 0, docente());
    VersionContenido snapshotOriginal = versiones.listar(contenidoId).get(0);
    long versionTrasPublicar = contenidos.buscar(contenidoId).orElseThrow().version();

    reloj.set(AHORA);
    ContenidoService contenidosService =
        new ContenidoService(
            contenidos, idempotencia, acceso, reloj, new SequentialIdGenerator(), cacheContenido);
    Contenido editado =
        contenidosService.actualizar(
            contenidoId,
            new ActualizarContenidoCommand("Titulo v2", "Descripcion v2", "Texto v2", null, null),
            versionTrasPublicar,
            docente());

    assertThat(versiones.listar(contenidoId)).containsExactly(snapshotOriginal);
    assertThat(snapshotOriginal.titulo()).isEqualTo("Titulo del contenido");

    ResultadoVersion segunda =
        servicio.publicar(contenidoId, null, "pub-2", editado.version(), docente());

    assertThat(segunda.creada()).isTrue();
    assertThat(segunda.version().numero()).isEqualTo(2);
    assertThat(segunda.version().titulo()).isEqualTo("Titulo v2");
    assertThat(segunda.version().descripcion()).isEqualTo("Descripcion v2");
    assertThat(segunda.version().contenidoTexto()).isEqualTo("Texto v2");
    assertThat(segunda.version().publicadoEn()).isEqualTo(AHORA);
    assertThat(segunda.version().hashContenido()).isNotEqualTo(primera.version().hashContenido());

    assertThat(versiones.listar(contenidoId)).containsExactly(snapshotOriginal, segunda.version());
    assertThat(versiones.listar(contenidoId).get(0).titulo()).isEqualTo("Titulo del contenido");
    assertThat(versiones.listar(contenidoId).get(0).numero()).isEqualTo(1);
    assertThat(versiones.guardadas).isEqualTo(2);

    Contenido guardado = contenidos.buscar(contenidoId).orElseThrow();
    assertThat(guardado.estado()).isEqualTo(EstadoContenido.PUBLICADO);
    assertThat(guardado.ultimaVersion()).isEqualTo(2);

    assertThat(outbox.eventos)
        .extracting(OutboxEvent::tipo)
        .containsExactly("ContenidoPublicado", "ContenidoVersionado");
    assertEventoVersionado(outbox.eventos.get(1), contenidoId);
  }

  private static void assertEventoPublicado(OutboxEvent evento, UUID contenidoId) {
    assertThat(evento.tipo()).isEqualTo("ContenidoPublicado");
    assertThat(evento.topico()).isEqualTo("mp.cnt.contenido.v1");
    assertThat(evento.agregadoTipo()).isEqualTo("Contenido");
    assertThat(evento.agregadoId()).isEqualTo(contenidoId);
    assertThat(evento.tenantId()).isEqualTo(TENANT);
    assertThat(evento.correlationId()).isNotBlank();
    assertThat(evento.ocurridoEn()).isEqualTo(ANTES);
    assertThat(evento.datos())
        .containsEntry("contenidoId", contenidoId)
        .containsEntry("aulaId", AULA)
        .containsEntry("unidadId", UNIDAD)
        .containsEntry("tipoContenido", "TEXTO")
        .containsEntry("numeroVersion", 1)
        .containsEntry("archivoId", null)
        .containsEntry("publicadoEn", ANTES.toEpochMilli())
        .doesNotContainKeys("titulo", "descripcion", "contenidoTexto", "url");
  }

  private static void assertEventoVersionado(OutboxEvent evento, UUID contenidoId) {
    assertThat(evento.agregadoId()).isEqualTo(contenidoId);
    assertThat(evento.ocurridoEn()).isEqualTo(AHORA);
    assertThat(evento.datos())
        .containsEntry("contenidoId", contenidoId)
        .containsEntry("aulaId", AULA)
        .containsEntry("numeroVersion", 2)
        .containsEntry("archivoId", null)
        .containsEntry("publicadoEn", AHORA.toEpochMilli())
        .doesNotContainKey("unidadId");
  }

  @Test
  void aStaleIfMatchIsRejectedWithVersionDesactualizadaAndNoSideEffects() {
    UUID contenidoId = id(103);
    contenidos.crear(borrador(contenidoId, TipoContenido.TEXTO, null));

    assertThatThrownBy(() -> servicio.publicar(contenidoId, null, "pub-1", 99, docente()))
        .isInstanceOfSatisfying(
            VersionDesactualizadaException.class,
            error -> assertThat(error.code()).isEqualTo("VERSION_DESACTUALIZADA"));

    assertThat(versiones.guardadas).isZero();
    assertThat(outbox.eventos).isEmpty();
    Contenido guardado = contenidos.buscar(contenidoId).orElseThrow();
    assertThat(guardado.estado()).isEqualTo(EstadoContenido.BORRADOR);
    assertThat(guardado.version()).isZero();
  }

  @Test
  void aClosedClassroomRejectsPublicationAndNewVersionsButKeepsHistoryReadable() {
    UUID contenidoId = id(106);
    contenidos.crear(borrador(contenidoId, TipoContenido.TEXTO, null));
    ResultadoVersion primera = servicio.publicar(contenidoId, null, "pub-1", 0, docente());
    long versionActual = contenidos.buscar(contenidoId).orElseThrow().version();
    proyecciones.marcarAulaCerrada(AULA, AHORA);

    assertThatThrownBy(
            () -> servicio.publicar(contenidoId, null, "pub-2", versionActual, docente()))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-AULA-CERRADA"));
    UUID otroId = id(107);
    contenidos.crear(borrador(otroId, TipoContenido.TEXTO, null));
    assertThatThrownBy(() -> servicio.publicar(otroId, null, "pub-3", 0, docente()))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-AULA-CERRADA"));

    assertThat(servicio.listar(contenidoId, docente())).containsExactly(primera.version());
    assertThat(versiones.guardadas).isEqualTo(1);
    assertThat(outbox.eventos).hasSize(1);
    assertThat(contenidos.buscar(contenidoId).orElseThrow().ultimaVersion()).isEqualTo(1);
  }

  @Test
  void onlyTheOwningTeacherPublishesOrListsVersions() {
    UUID contenidoId = id(104);
    contenidos.crear(borrador(contenidoId, TipoContenido.TEXTO, null));
    Actor estudiante = actor(ESTUDIANTE, Rol.ESTUDIANTE);

    assertThatThrownBy(() -> servicio.publicar(contenidoId, null, "k1", 0, estudiante))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(
            () -> servicio.publicar(contenidoId, null, "k2", 0, actor(OTRO_DOCENTE, Rol.DOCENTE)))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(
            () ->
                servicio.publicar(
                    contenidoId, null, "k3", 0, actor(ADMINISTRADOR, Rol.ADMINISTRADOR)))
        .isInstanceOf(AccessDeniedException.class);

    assertThat(versiones.guardadas).isZero();
    assertThat(outbox.eventos).isEmpty();

    ResultadoVersion publicada = servicio.publicar(contenidoId, null, "k4", 0, docente());
    assertThat(servicio.listar(contenidoId, docente())).containsExactly(publicada.version());
    assertThat(servicio.listar(contenidoId, estudiante)).containsExactly(publicada.version());
  }

  @Test
  void aFileThatIsNotReleasedBlocksPublicationWithArchivoEnCuarentena() {
    UUID contenidoId = id(105);
    contenidos.crear(borrador(contenidoId, TipoContenido.ARCHIVO, ARCHIVO));

    assertThatThrownBy(() -> servicio.publicar(contenidoId, null, "k1", 0, docente()))
        .isInstanceOfSatisfying(
            ArchivoEnCuarentenaException.class,
            error -> assertThat(error.code()).isEqualTo("ARCHIVO_EN_CUARENTENA"));

    archivos.conEstado(TENANT, ARCHIVO, EstadoArchivo.CUARENTENA, AHORA);
    assertThatThrownBy(() -> servicio.publicar(contenidoId, null, "k2", 0, docente()))
        .isInstanceOfSatisfying(
            ArchivoEnCuarentenaException.class,
            error -> assertThat(error.code()).isEqualTo("ARCHIVO_EN_CUARENTENA"));

    Contenido bloqueado = contenidos.buscar(contenidoId).orElseThrow();
    assertThat(bloqueado.estado()).isEqualTo(EstadoContenido.BORRADOR);
    assertThat(bloqueado.version()).isZero();
    assertThat(versiones.guardadas).isZero();
    assertThat(outbox.eventos).isEmpty();

    archivos.conEstado(TENANT, ARCHIVO, EstadoArchivo.DISPONIBLE, AHORA);
    ResultadoVersion publicada = servicio.publicar(contenidoId, null, "k3", 0, docente());

    assertThat(publicada.creada()).isTrue();
    assertThat(publicada.version().archivoId()).isEqualTo(ARCHIVO);
    assertThat(outbox.eventos).hasSize(1);
    assertThat(outbox.eventos.get(0).tipo()).isEqualTo("ContenidoPublicado");
    assertThat(outbox.eventos.get(0).datos())
        .containsEntry("archivoId", ARCHIVO)
        .containsEntry("tipoContenido", "ARCHIVO");
  }

  private static Contenido borrador(UUID id, TipoContenido tipo, @Nullable UUID archivoId) {
    return Contenido.nuevo(
        id,
        TENANT,
        AULA,
        UNIDAD,
        "Titulo del contenido",
        "Descripcion",
        tipo,
        tipo == TipoContenido.TEXTO ? "Texto original" : null,
        tipo == TipoContenido.ENLACE ? "https://mentora.example/viejo" : null,
        tipo == TipoContenido.ARCHIVO ? archivoId : null,
        DOCENTE,
        ANTES);
  }

  private static Actor docente() {
    return actor(DOCENTE, Rol.DOCENTE);
  }

  private static Actor actor(UUID actorId, Rol rol) {
    return new Actor(actorId, TENANT, Set.of(rol));
  }

  private static UUID id(int suffix) {
    return UUID.fromString("0190f2b4-0000-7000-8000-%012d".formatted(suffix));
  }
}

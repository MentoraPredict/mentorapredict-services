package ec.edu.mentora.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.domain.VersionContenido;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.error.ValidationException;
import ec.edu.mentora.testing.FixedClockProvider;
import ec.edu.mentora.testing.SequentialIdGenerator;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Idempotency replays, visibility of history, overrides and failure modes of publication. */
@SuppressWarnings("NullAway")
class VersionContenidoHistorialTest {

  private static final UUID TENANT = id(1);
  private static final UUID AULA = id(10);
  private static final UUID UNIDAD = id(20);
  private static final UUID DOCENTE = id(30);
  private static final UUID ESTUDIANTE = id(32);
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
  void replayingTheSameKeyReturnsTheOriginalVersionWithoutNewEffects() {
    UUID contenidoId = id(106);
    contenidos.crear(borrador(contenidoId, TipoContenido.TEXTO, null));
    ResultadoVersion primera = servicio.publicar(contenidoId, null, "pub-1", 0, docente());
    reloj.set(AHORA);

    ResultadoVersion repetida =
        servicio.publicar(
            contenidoId,
            new PublicarVersionCommand("Texto que no debe publicarse", null, null),
            "pub-1",
            0,
            docente());

    assertThat(repetida.creada()).isFalse();
    assertThat(repetida.version()).isEqualTo(primera.version());
    assertThat(versiones.guardadas).isEqualTo(1);
    assertThat(outbox.eventos).hasSize(1);
    assertThat(contenidos.buscar(contenidoId).orElseThrow().contenidoTexto())
        .isEqualTo("Texto original");
  }

  @Test
  void theHistoryIsHiddenUntilPublishedAndWhileTheFileIsBlocked() {
    UUID textoId = id(107);
    contenidos.crear(borrador(textoId, TipoContenido.TEXTO, null));
    Actor estudiante = actor(ESTUDIANTE, Rol.ESTUDIANTE);

    assertThatThrownBy(() -> servicio.listar(textoId, estudiante))
        .isInstanceOfSatisfying(
            NotFoundException.class, error -> assertThat(error.code()).isEqualTo("CNT-404"));

    servicio.publicar(textoId, null, "pub-texto", 0, docente());
    assertThat(servicio.listar(textoId, estudiante)).hasSize(1);

    UUID archivoId = id(108);
    UUID archivo = id(50);
    contenidos.crear(borrador(archivoId, TipoContenido.ARCHIVO, archivo));
    archivos.conEstado(TENANT, archivo, EstadoArchivo.DISPONIBLE, ANTES);
    servicio.publicar(archivoId, null, "pub-archivo", 0, docente());
    assertThat(servicio.listar(archivoId, estudiante)).hasSize(1);

    archivos.conEstado(TENANT, archivo, EstadoArchivo.CUARENTENA, AHORA);
    assertThatThrownBy(() -> servicio.listar(archivoId, estudiante))
        .isInstanceOfSatisfying(
            NotFoundException.class, error -> assertThat(error.code()).isEqualTo("CNT-404"));
    assertThat(servicio.listar(archivoId, docente())).hasSize(1);
  }

  @Test
  void publishingAppliesTheOptionalBodyOverridesToTheSnapshotAndWorkingCopy() {
    UUID textoId = id(109);
    contenidos.crear(borrador(textoId, TipoContenido.TEXTO, null));

    ResultadoVersion publicada =
        servicio.publicar(
            textoId,
            new PublicarVersionCommand("Texto publicado", null, null),
            "k-texto",
            0,
            docente());

    assertThat(publicada.version().contenidoTexto()).isEqualTo("Texto publicado");
    assertThat(contenidos.buscar(textoId).orElseThrow().contenidoTexto())
        .isEqualTo("Texto publicado");
    assertThat(outbox.eventos.get(0).datos()).containsEntry("tipoContenido", "TEXTO");

    UUID enlaceId = id(110);
    contenidos.crear(borrador(enlaceId, TipoContenido.ENLACE, null));
    ResultadoVersion enlace =
        servicio.publicar(
            enlaceId,
            new PublicarVersionCommand(null, "https://mentora.example/nuevo", null),
            "k-enlace",
            0,
            docente());

    assertThat(enlace.version().url()).isEqualTo("https://mentora.example/nuevo");
    assertThat(outbox.eventos.get(1).datos()).containsEntry("tipoContenido", "ENLACE");
  }

  @Test
  void anInconsistentHistoryIsRejectedWithConflict() {
    UUID contenidoId = id(111);
    contenidos.crear(borrador(contenidoId, TipoContenido.TEXTO, null));
    versiones.guardar(
        new VersionContenido(
            id(150),
            TENANT,
            contenidoId,
            1,
            "Titulo",
            null,
            TipoContenido.TEXTO,
            "Texto",
            null,
            null,
            DOCENTE,
            ANTES,
            "hash"));

    assertThatThrownBy(() -> servicio.publicar(contenidoId, null, "k-conflicto", 0, docente()))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-VERSION-CONFLICTO"));
    assertThat(contenidos.buscar(contenidoId).orElseThrow().estado())
        .isEqualTo(EstadoContenido.BORRADOR);
  }

  @Test
  void aBlankKeyOrUnknownContentIsRejected() {
    UUID contenidoId = id(112);
    contenidos.crear(borrador(contenidoId, TipoContenido.TEXTO, null));

    assertThatThrownBy(() -> servicio.publicar(contenidoId, null, "  ", 0, docente()))
        .isInstanceOfSatisfying(
            ValidationException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-IDEMPOTENCIA"));
    assertThatThrownBy(() -> servicio.publicar(id(999), null, "k", 0, docente()))
        .isInstanceOfSatisfying(
            NotFoundException.class, error -> assertThat(error.code()).isEqualTo("CNT-404"));
    assertThatThrownBy(() -> servicio.listar(id(999), docente()))
        .isInstanceOfSatisfying(
            NotFoundException.class, error -> assertThat(error.code()).isEqualTo("CNT-404"));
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

package ec.edu.mentora.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.testing.FixedClockProvider;
import ec.edu.mentora.testing.SequentialIdGenerator;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Cache of published contents per classroom: hit rate, filters, invalidation and quarantine. */
@SuppressWarnings("NullAway")
class ContenidoServiceCacheTest {

  private static final UUID TENANT = id(1);
  private static final UUID AULA = id(10);
  private static final UUID UNIDAD = id(20);
  private static final UUID DOCENTE = id(30);
  private static final UUID ESTUDIANTE = id(32);
  private static final UUID ARCHIVO = id(40);
  private static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:05:00Z");

  private final ContenidoEnMemoria contenidos = new ContenidoEnMemoria();
  private final ProyeccionesEnMemoria proyecciones = new ProyeccionesEnMemoria();
  private final ArchivosEnMemoria archivos = new ArchivosEnMemoria();
  private final IdempotenciaEnMemoria idempotencia = new IdempotenciaEnMemoria();
  private final VersionesEnMemoria versiones = new VersionesEnMemoria();
  private final OutboxEnMemoria outbox = new OutboxEnMemoria();
  private final CuarentenasEnMemoria cuarentenas = new CuarentenasEnMemoria();
  private final FixedClockProvider reloj = new FixedClockProvider(ANTES);
  private final SequentialIdGenerator ids = new SequentialIdGenerator();
  private final AccesoContenido acceso = new AccesoContenido(proyecciones, archivos);
  private final EventosContenido eventos = new EventosContenido(ids);
  private final MetricasCacheContenido metricasCache =
      new MetricasCacheContenido(new SimpleMeterRegistry());
  private final CacheContenidoEnMemoria cache = new CacheContenidoEnMemoria();
  private final CacheContenidoAplicacion cacheContenido =
      new CacheContenidoAplicacion(contenidos, cache, metricasCache);
  private final PublicadorContenido publicador =
      new PublicadorContenido(contenidos, versiones, outbox, eventos, acceso, cacheContenido);
  private final VersionContenidoService versionesService =
      new VersionContenidoService(
          contenidos, versiones, idempotencia, publicador, acceso, reloj, ids);
  private final CuarentenaService cuarentenaService =
      new CuarentenaService(
          contenidos,
          cuarentenas,
          outbox,
          eventos,
          new MetricasArchivos(new SimpleMeterRegistry()),
          ids,
          cacheContenido);
  private final ContenidoService servicio =
      new ContenidoService(contenidos, idempotencia, acceso, reloj, ids, cacheContenido);

  @BeforeEach
  void preparar() {
    proyecciones.aulaConTitular(AULA, DOCENTE);
    proyecciones.unidadEnAula(UNIDAD, AULA, ANTES);
  }

  @Test
  void repeatedClassroomReadsReachAtLeastEightyPercentHitRate() {
    contenidos.crear(contenido(id(1), TipoContenido.TEXTO, EstadoContenido.PUBLICADO, null));
    contenidos.crear(contenido(id(2), TipoContenido.ENLACE, EstadoContenido.PUBLICADO, null));
    Actor estudiante = actor(ESTUDIANTE, Rol.ESTUDIANTE);

    for (int i = 0; i < 10; i++) {
      assertThat(servicio.listar(AULA, null, null, null, estudiante))
          .extracting(Contenido::id)
          .containsExactly(id(1), id(2));
    }

    double total = metricasCache.aciertos() + metricasCache.fallos();
    assertThat(metricasCache.fallos()).isEqualTo(1);
    assertThat(metricasCache.aciertos()).isEqualTo(9);
    assertThat(metricasCache.aciertos() / total).isGreaterThanOrEqualTo(0.80);
  }

  @Test
  void cachedReadsApplyFiltersAndNeverHideTheOwnersDraftList() {
    contenidos.crear(contenido(id(1), TipoContenido.TEXTO, EstadoContenido.BORRADOR, null));
    contenidos.crear(contenido(id(2), TipoContenido.TEXTO, EstadoContenido.EN_CUARENTENA, null));
    contenidos.crear(contenido(id(3), TipoContenido.TEXTO, EstadoContenido.PUBLICADO, null));
    contenidos.crear(contenido(id(4), TipoContenido.ARCHIVO, EstadoContenido.PUBLICADO, ARCHIVO));
    archivos.conEstado(TENANT, ARCHIVO, EstadoArchivo.DISPONIBLE, ANTES);
    Actor estudiante = actor(ESTUDIANTE, Rol.ESTUDIANTE);

    assertThat(servicio.listar(AULA, null, null, null, estudiante))
        .extracting(Contenido::id)
        .containsExactly(id(3), id(4));
    assertThat(servicio.listar(AULA, null, EstadoContenido.BORRADOR, null, estudiante)).isEmpty();
    assertThat(servicio.listar(AULA, UNIDAD, null, TipoContenido.ARCHIVO, estudiante))
        .extracting(Contenido::id)
        .containsExactly(id(4));
    assertThat(servicio.listar(AULA, null, null, null, docente()))
        .extracting(Contenido::id)
        .containsExactly(id(1), id(2), id(3), id(4));
    assertThat(servicio.listar(AULA, null, EstadoContenido.PUBLICADO, null, docente()))
        .extracting(Contenido::id)
        .containsExactly(id(3), id(4));
    assertThat(metricasCache.fallos()).isEqualTo(1);
    assertThat(metricasCache.aciertos()).isEqualTo(3);
  }

  @Test
  void readingPublishedContentByIdMissesOnceThenHitsAndNeverWarmsOnDrafts() {
    contenidos.crear(contenido(id(1), TipoContenido.TEXTO, EstadoContenido.BORRADOR, null));
    contenidos.crear(contenido(id(3), TipoContenido.TEXTO, EstadoContenido.PUBLICADO, null));

    assertThat(servicio.obtener(id(3), actor(ESTUDIANTE, Rol.ESTUDIANTE)).id()).isEqualTo(id(3));
    assertThat(servicio.obtener(id(3), actor(ESTUDIANTE, Rol.ESTUDIANTE)).id()).isEqualTo(id(3));
    assertThat(servicio.obtener(id(1), docente()).estado()).isEqualTo(EstadoContenido.BORRADOR);

    assertThat(metricasCache.fallos()).isEqualTo(1);
    assertThat(metricasCache.aciertos()).isEqualTo(1);
    assertThat(cache.contienePublicado(TENANT, AULA, id(3))).isTrue();
    assertThat(cache.contienePublicado(TENANT, AULA, id(1))).isFalse();
  }

  @Test
  void publishingANewVersionInvalidatesTheClassroomWithinOneSecond() {
    contenidos.crear(contenido(id(7), TipoContenido.TEXTO, EstadoContenido.BORRADOR, null));

    versionesService.publicar(id(7), null, "pub-1", 0, docente());
    Contenido primera = contenidos.buscar(id(7)).orElseThrow();
    Actor estudiante = actor(ESTUDIANTE, Rol.ESTUDIANTE);
    assertThat(servicio.listar(AULA, null, null, null, estudiante))
        .extracting(Contenido::ultimaVersion)
        .containsExactly(1);
    assertThat(cache.contienePublicado(TENANT, AULA, id(7))).isTrue();

    int invalidacionesAntes = cache.invalidaciones;
    long inicio = System.nanoTime();
    versionesService.publicar(id(7), null, "pub-2", primera.version(), docente());
    Duration transcurrido = Duration.ofNanos(System.nanoTime() - inicio);

    assertThat(transcurrido).isLessThanOrEqualTo(Duration.ofSeconds(1));
    assertThat(cache.invalidaciones).isEqualTo(invalidacionesAntes + 1);
    assertThat(cache.leerPublicados(TENANT, AULA)).isEmpty();
    assertThat(servicio.listar(AULA, null, null, null, estudiante))
        .extracting(Contenido::ultimaVersion)
        .containsExactly(2);
    assertThat(metricasCache.fallos()).isEqualTo(2);
  }

  @Test
  void editingPublishedContentInvalidatesTheClassroomCache() {
    contenidos.crear(contenido(id(8), TipoContenido.TEXTO, EstadoContenido.PUBLICADO, null));
    Actor estudiante = actor(ESTUDIANTE, Rol.ESTUDIANTE);
    Contenido actual = contenidos.buscar(id(8)).orElseThrow();
    assertThat(servicio.listar(AULA, null, null, null, estudiante))
        .extracting(Contenido::titulo)
        .containsExactly("Titulo " + id(8));

    servicio.actualizar(
        id(8),
        new ActualizarContenidoCommand("Titulo editado", null, null, null, null),
        actual.version(),
        docente());

    assertThat(cache.invalidaciones).isEqualTo(1);
    assertThat(cache.leerPublicados(TENANT, AULA)).isEmpty();
    assertThat(servicio.listar(AULA, null, null, null, estudiante))
        .extracting(Contenido::titulo)
        .containsExactly("Titulo editado");
  }

  @Test
  void quarantineInvalidatesTheClassroomAndIsNeverCachedOrServed() {
    contenidos.crear(contenido(id(9), TipoContenido.ARCHIVO, EstadoContenido.PUBLICADO, ARCHIVO));
    archivos.conEstado(TENANT, ARCHIVO, EstadoArchivo.DISPONIBLE, ANTES);
    Actor estudiante = actor(ESTUDIANTE, Rol.ESTUDIANTE);
    assertThat(servicio.listar(AULA, null, null, null, estudiante))
        .extracting(Contenido::id)
        .containsExactly(id(9));
    assertThat(cache.contienePublicado(TENANT, AULA, id(9))).isTrue();

    cuarentenaService.cuarentenar(TENANT, ARCHIVO, "Antivirus rejected", id(900), AHORA);

    assertThat(contenidos.buscar(id(9)).orElseThrow().estado())
        .isEqualTo(EstadoContenido.EN_CUARENTENA);
    assertThat(cache.invalidaciones).isEqualTo(1);
    assertThat(cache.leerPublicados(TENANT, AULA)).isEmpty();
    assertThat(servicio.listar(AULA, null, null, null, estudiante)).isEmpty();
    assertThat(cache.contienePublicado(TENANT, AULA, id(9))).isFalse();
    assertThatThrownBy(() -> servicio.obtener(id(9), estudiante))
        .isInstanceOfSatisfying(
            NotFoundException.class, error -> assertThat(error.code()).isEqualTo("CNT-404"));
    cache.guardarPublicados(TENANT, AULA, List.of(contenidos.buscar(id(9)).orElseThrow()));
    assertThat(cache.leerPublicados(TENANT, AULA).orElseThrow()).isEmpty();
  }

  @Test
  void aDisabledCacheFallsBackToTheRepositoryWithoutRecordingMetrics() {
    contenidos.crear(contenido(id(1), TipoContenido.TEXTO, EstadoContenido.BORRADOR, null));
    contenidos.crear(contenido(id(3), TipoContenido.TEXTO, EstadoContenido.PUBLICADO, null));
    cache.habilitado = false;

    assertThat(servicio.listar(AULA, null, null, null, actor(ESTUDIANTE, Rol.ESTUDIANTE)))
        .extracting(Contenido::id)
        .containsExactly(id(3));
    assertThat(metricasCache.aciertos()).isZero();
    assertThat(metricasCache.fallos()).isZero();
    assertThat(cache.invalidaciones).isZero();
  }

  private static Contenido contenido(
      UUID id, TipoContenido tipo, EstadoContenido estado, UUID archivoId) {
    Contenido base =
        Contenido.nuevo(
            id,
            TENANT,
            AULA,
            UNIDAD,
            "Titulo " + id,
            null,
            tipo,
            tipo == TipoContenido.TEXTO ? "Texto" : null,
            tipo == TipoContenido.ENLACE ? "https://mentora.example/x" : null,
            tipo == TipoContenido.ARCHIVO ? archivoId : null,
            DOCENTE,
            ANTES);
    if (estado == EstadoContenido.PUBLICADO) {
      return base.enviarARevision(AHORA).publicar(1, AHORA);
    }
    if (estado == EstadoContenido.EN_CUARENTENA) {
      return base.enviarARevision(AHORA);
    }
    return base;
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

package ec.edu.mentora.content.application;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.TipoContenido;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Read-through hit/miss accounting and after-commit invalidation of the content cache. */
@SuppressWarnings("NullAway")
class CacheContenidoAplicacionTest {

  private static final UUID TENANT = id(1);
  private static final UUID AULA = id(10);
  private static final UUID PUBLICADO = id(100);
  private static final UUID BORRADOR = id(101);
  private static final UUID CUARENTENA = id(102);
  private static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:05:00Z");

  private final ContenidoEnMemoria contenidos = new ContenidoEnMemoria();
  private final CacheContenidoEnMemoria cache = new CacheContenidoEnMemoria();
  private final MetricasCacheContenido metricas =
      new MetricasCacheContenido(new SimpleMeterRegistry());
  private final CacheContenidoAplicacion aplicacion =
      new CacheContenidoAplicacion(contenidos, cache, metricas);

  @BeforeEach
  void preparar() {
    contenidos.crear(contenido(PUBLICADO, EstadoContenido.PUBLICADO));
    contenidos.crear(contenido(BORRADOR, EstadoContenido.BORRADOR));
    contenidos.crear(contenido(CUARENTENA, EstadoContenido.EN_CUARENTENA));
  }

  @AfterEach
  void limpiar() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void missesLoadOnlyPublishedContentsAndThenServeHits() {
    List<Contenido> primera = aplicacion.publicadosDeAula(TENANT, AULA);
    List<Contenido> segunda = aplicacion.publicadosDeAula(TENANT, AULA);

    assertThat(primera).extracting(Contenido::id).containsExactly(PUBLICADO);
    assertThat(segunda).isEqualTo(primera);
    assertThat(metricas.fallos()).isEqualTo(1);
    assertThat(metricas.aciertos()).isEqualTo(1);
  }

  @Test
  void resolvesACachedContentThroughItsClassroomPointer() {
    assertThat(aplicacion.buscarPublicado(TENANT, PUBLICADO)).isEmpty();

    aplicacion.calentarAula(TENANT, AULA);

    assertThat(aplicacion.buscarPublicado(TENANT, PUBLICADO))
        .map(Contenido::id)
        .contains(PUBLICADO);
    assertThat(aplicacion.buscarPublicado(TENANT, CUARENTENA)).isEmpty();
    assertThat(metricas.fallos()).isEqualTo(1);
    assertThat(metricas.aciertos()).isEqualTo(1);
  }

  @Test
  void invalidatesAfterCommitWhenATransactionIsActive() {
    cache.guardarPublicados(TENANT, AULA, List.of(contenido(PUBLICADO, EstadoContenido.PUBLICADO)));
    TransactionSynchronizationManager.initSynchronization();

    aplicacion.invalidarAula(TENANT, AULA);

    assertThat(cache.invalidaciones).isZero();
    assertThat(cache.leerPublicados(TENANT, AULA)).isPresent();
    TransactionSynchronizationManager.getSynchronizations()
        .forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
    assertThat(cache.invalidaciones).isEqualTo(1);
    assertThat(cache.leerPublicados(TENANT, AULA)).isEmpty();
  }

  @Test
  void invalidatesImmediatelyWithoutATransaction() {
    aplicacion.invalidarAula(TENANT, AULA);

    assertThat(cache.invalidaciones).isEqualTo(1);
  }

  @Test
  void aDisabledCacheSkipsReadThroughAndInvalidation() {
    cache.habilitado = false;

    assertThat(aplicacion.habilitado()).isFalse();
    assertThat(aplicacion.buscarPublicado(TENANT, PUBLICADO)).isEmpty();
    aplicacion.calentarAula(TENANT, AULA);
    aplicacion.invalidarAula(TENANT, AULA);
    assertThat(metricas.fallos()).isZero();
    assertThat(metricas.aciertos()).isZero();
    assertThat(cache.invalidaciones).isZero();
  }

  private static Contenido contenido(UUID id, EstadoContenido estado) {
    Contenido base =
        Contenido.nuevo(
            id,
            TENANT,
            AULA,
            id(20),
            "Titulo " + id,
            null,
            TipoContenido.TEXTO,
            "Texto",
            null,
            null,
            id(30),
            ANTES);
    if (estado == EstadoContenido.PUBLICADO) {
      return base.enviarARevision(AHORA).publicar(1, AHORA);
    }
    if (estado == EstadoContenido.EN_CUARENTENA) {
      return base.enviarARevision(AHORA);
    }
    return base;
  }

  private static UUID id(int suffix) {
    return UUID.fromString("0190f2b4-0000-7000-8000-%012d".formatted(suffix));
  }
}

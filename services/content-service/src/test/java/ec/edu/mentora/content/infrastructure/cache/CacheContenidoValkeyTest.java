package ec.edu.mentora.content.infrastructure.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.TipoContenido;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.json.JsonMapper;

/** Keying, TTL, published-only policy and outage fallback of the Valkey content cache. */
@SuppressWarnings({"unchecked", "NullAway"})
class CacheContenidoValkeyTest {

  private static final UUID TENANT = id(1);
  private static final UUID AULA = id(10);
  private static final UUID CONTENIDO = id(100);
  private static final UUID OTRO_CONTENIDO = id(101);
  private static final UUID ARCHIVO = id(200);
  private static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:05:00Z");
  private static final String CLAVE_AULA = "contenido:" + TENANT + ":" + AULA;
  private static final String CLAVE_CONTENIDO = "contenido:" + TENANT + ":" + CONTENIDO + ":aula";

  private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
  private final ValueOperations<String, String> valores = mock(ValueOperations.class);
  private final JsonMapper json = JsonMapper.builder().build();
  private final CacheContenidoValkey cache =
      new CacheContenidoValkey(redis, json, Duration.ofHours(1));

  @BeforeEach
  void preparar() {
    when(redis.opsForValue()).thenReturn(valores);
  }

  @Test
  void storesOnlyPublishedContentsUnderTheClassroomKeyWithOneHourTtl() {
    Contenido publicado =
        contenido(CONTENIDO, TipoContenido.TEXTO, EstadoContenido.PUBLICADO, null);
    Contenido borrador =
        contenido(OTRO_CONTENIDO, TipoContenido.TEXTO, EstadoContenido.BORRADOR, null);
    Contenido cuarentena =
        contenido(id(102), TipoContenido.ARCHIVO, EstadoContenido.EN_CUARENTENA, ARCHIVO);

    cache.guardarPublicados(TENANT, AULA, List.of(publicado, borrador, cuarentena));

    ArgumentCaptor<String> valor = ArgumentCaptor.forClass(String.class);
    verify(valores).set(eq(CLAVE_AULA), valor.capture(), eq(Duration.ofHours(1)));
    assertThat(json.readTree(valor.getValue()).size()).isEqualTo(1);
    assertThat(json.readTree(valor.getValue()).get(0).path("id").asString())
        .isEqualTo(CONTENIDO.toString());
    verify(valores).set(CLAVE_CONTENIDO, AULA.toString(), Duration.ofHours(1));
    verify(valores, never())
        .set(
            eq("contenido:" + TENANT + ":" + OTRO_CONTENIDO + ":aula"),
            anyString(),
            any(Duration.class));
    verify(valores, never())
        .set(eq("contenido:" + TENANT + ":" + id(102) + ":aula"), anyString(), any(Duration.class));
  }

  @Test
  void readsTheClassroomListAndFiltersQuarantinedEntriesDefensively() {
    when(valores.get(CLAVE_AULA))
        .thenReturn(
            json.writeValueAsString(
                List.of(
                    contenido(CONTENIDO, TipoContenido.TEXTO, EstadoContenido.PUBLICADO, null),
                    contenido(
                        id(102), TipoContenido.ARCHIVO, EstadoContenido.EN_CUARENTENA, ARCHIVO))));

    assertThat(cache.habilitado()).isTrue();
    assertThat(cache.leerPublicados(TENANT, AULA).orElseThrow())
        .extracting(Contenido::id)
        .containsExactly(CONTENIDO);
  }

  @Test
  void returnsEmptyWhenTheClassroomKeyIsMissingOrCorrupt() {
    when(valores.get(CLAVE_AULA)).thenReturn(null);
    assertThat(cache.leerPublicados(TENANT, AULA)).isEmpty();

    when(valores.get(CLAVE_AULA)).thenReturn("not-json");
    assertThat(cache.leerPublicados(TENANT, AULA)).isEmpty();
  }

  @Test
  void resolvesTheClassroomPointerAndInvalidatesListAndPointers() {
    Contenido publicado =
        contenido(CONTENIDO, TipoContenido.TEXTO, EstadoContenido.PUBLICADO, null);
    when(valores.get(CLAVE_CONTENIDO)).thenReturn(AULA.toString());
    when(valores.get(CLAVE_AULA)).thenReturn(json.writeValueAsString(List.of(publicado)));

    assertThat(cache.buscarAula(TENANT, CONTENIDO)).contains(AULA);

    cache.invalidarAula(TENANT, AULA);

    verify(redis)
        .delete(
            org.mockito.ArgumentMatchers.<java.util.Collection<String>>argThat(
                claves ->
                    claves.containsAll(List.of(CLAVE_AULA, CLAVE_CONTENIDO))
                        && claves.size() == 2));
  }

  @Test
  void aValkeyOutageDegradesToAMissWithoutFailingTheOperation() {
    when(valores.get(anyString())).thenThrow(new IllegalStateException("Valkey unavailable"));
    doThrow(new IllegalStateException("Valkey unavailable"))
        .when(valores)
        .set(anyString(), anyString(), any(Duration.class));
    when(redis.delete(anyCollection())).thenThrow(new IllegalStateException("Valkey unavailable"));

    assertThat(cache.leerPublicados(TENANT, AULA)).isEmpty();
    assertThat(cache.buscarAula(TENANT, CONTENIDO)).isEmpty();
    assertThatCode(
            () ->
                cache.guardarPublicados(
                    TENANT,
                    AULA,
                    List.of(
                        contenido(
                            CONTENIDO, TipoContenido.TEXTO, EstadoContenido.PUBLICADO, null))))
        .doesNotThrowAnyException();
    assertThatCode(() -> cache.invalidarAula(TENANT, AULA)).doesNotThrowAnyException();
  }

  @Test
  void noopAdapterDisablesTheCache() {
    CacheContenidoNoop noop = new CacheContenidoNoop();

    assertThat(noop.habilitado()).isFalse();
    assertThat(noop.leerPublicados(TENANT, AULA)).isEmpty();
    assertThat(noop.buscarAula(TENANT, CONTENIDO)).isEmpty();
    assertThatCode(() -> noop.guardarPublicados(TENANT, AULA, List.of()))
        .doesNotThrowAnyException();
    assertThatCode(() -> noop.invalidarAula(TENANT, AULA)).doesNotThrowAnyException();
  }

  private static Contenido contenido(
      UUID id, TipoContenido tipo, EstadoContenido estado, UUID archivoId) {
    Contenido base =
        Contenido.nuevo(
            id,
            TENANT,
            AULA,
            id(20),
            "Titulo",
            null,
            tipo,
            tipo == TipoContenido.TEXTO ? "Texto" : null,
            null,
            archivoId,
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

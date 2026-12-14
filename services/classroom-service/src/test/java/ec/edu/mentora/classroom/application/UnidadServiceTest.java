package ec.edu.mentora.classroom.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.port.in.PublicarUnidadCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.application.port.out.CacheAulaPort;
import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.classroom.application.port.out.OutboxEvent;
import ec.edu.mentora.classroom.application.port.out.UnidadRepository;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.classroom.domain.Unidad;
import ec.edu.mentora.platform.error.ValidationException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Publication and listing of the units of a classroom. */
class UnidadServiceTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID NUEVA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
  private static final UUID EXISTENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f2");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final AccesoAula acceso = mock(AccesoAula.class);
  private final UnidadRepository unidades = mock(UnidadRepository.class);
  private final IdempotenciaRepository idempotencia = mock(IdempotenciaRepository.class);
  private final EventoOutboxPort outbox = mock(EventoOutboxPort.class);
  private final EventosContenido eventos = mock(EventosContenido.class);
  private final CacheAulaPort cache = mock(CacheAulaPort.class);
  private final ClockProvider reloj = mock(ClockProvider.class);
  private final IdGenerator ids = mock(IdGenerator.class);
  private final UnidadService servicio =
      new UnidadService(acceso, unidades, idempotencia, outbox, eventos, cache, reloj, ids);

  @BeforeEach
  void preparar() {
    when(reloj.clock()).thenReturn(Clock.fixed(AHORA, ZoneOffset.UTC));
    when(acceso.cargarParaEscritura(AULA, actor())).thenReturn(aula());
    when(eventos.unidadPublicada(any(), any())).thenReturn(evento());
  }

  @Test
  void publishingANewUnitSavesItEmitsOneEventAndInvalidatesTheCache() {
    when(idempotencia.reservar("clave-1", "publicar-unidad", NUEVA)).thenReturn(Optional.empty());
    when(ids.newId()).thenReturn(NUEVA);
    when(unidades.siguienteOrden(AULA)).thenReturn(3);

    ResultadoUnidad resultado = servicio.publicar(AULA, comando(null), "clave-1", actor());

    assertThat(resultado.creada()).isTrue();
    assertThat(resultado.unidad().id()).isEqualTo(NUEVA);
    assertThat(resultado.unidad().orden()).isEqualTo(3);
    verify(unidades).save(resultado.unidad());
    verify(outbox).guardar(any());
    verify(cache).invalidarAula(TENANT, AULA);
  }

  @Test
  void anExplicitPositionIsKept() {
    when(idempotencia.reservar(anyString(), anyString(), any())).thenReturn(Optional.empty());
    when(ids.newId()).thenReturn(NUEVA);

    ResultadoUnidad resultado = servicio.publicar(AULA, comando(7), "clave-1", actor());

    assertThat(resultado.unidad().orden()).isEqualTo(7);
    verify(unidades, never()).siguienteOrden(any());
  }

  @Test
  void aRepeatedKeyReturnsTheStoredUnitWithoutASecondEvent() {
    Unidad existente = unidad(EXISTENTE);
    when(idempotencia.reservar("clave-1", "publicar-unidad", NUEVA))
        .thenReturn(Optional.of(EXISTENTE));
    when(ids.newId()).thenReturn(NUEVA);
    when(unidades.find(AULA, EXISTENTE)).thenReturn(Optional.of(existente));

    ResultadoUnidad resultado = servicio.publicar(AULA, comando(null), "clave-1", actor());

    assertThat(resultado.creada()).isFalse();
    assertThat(resultado.unidad()).isEqualTo(existente);
    verify(unidades, never()).save(any());
    verify(outbox, never()).guardar(any());
    verify(cache, never()).invalidarAula(any(), any());
  }

  @Test
  void aBlankKeyIsRejected() {
    assertThatThrownBy(() -> servicio.publicar(AULA, comando(null), " ", actor()))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Idempotency-Key");
  }

  @Test
  void listingRequiresMembershipAndReturnsTheUnits() {
    Unidad existente = unidad(EXISTENTE);
    when(acceso.cargarYExigirMiembro(AULA, actor())).thenReturn(aula());
    when(unidades.listar(AULA)).thenReturn(List.of(existente));

    assertThat(servicio.listar(AULA, actor())).containsExactly(existente);
  }

  private static Actor actor() {
    return new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
  }

  private static PublicarUnidadCommand comando(@Nullable Integer orden) {
    return new PublicarUnidadCommand(
        "Unidad 1",
        "Descripcion",
        orden,
        LocalDate.parse("2026-09-01"),
        LocalDate.parse("2026-09-30"));
  }

  private static Aula aula() {
    return new Aula(
        AULA,
        2026,
        UUID.randomUUID(),
        UUID.randomUUID(),
        DOCENTE,
        "Matematicas 2A",
        "MAT-2A",
        EstadoAula.ACTIVA,
        AHORA,
        AHORA);
  }

  private static Unidad unidad(UUID id) {
    return new Unidad(
        id,
        AULA,
        "Unidad 1",
        "Descripcion",
        1,
        LocalDate.parse("2026-09-01"),
        LocalDate.parse("2026-09-30"),
        AHORA);
  }

  private static OutboxEvent evento() {
    return new OutboxEvent(
        TENANT,
        UUID.randomUUID(),
        "Unidad",
        NUEVA,
        "UnidadPublicada",
        TopicosAul.UNIDAD,
        "correlacion",
        AHORA,
        Map.of("unidadId", NUEVA));
  }
}

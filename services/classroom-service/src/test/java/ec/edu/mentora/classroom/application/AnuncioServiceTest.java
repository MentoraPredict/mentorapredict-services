package ec.edu.mentora.classroom.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.port.in.PublicarAnuncioCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.application.port.out.AnuncioRepository;
import ec.edu.mentora.classroom.application.port.out.CacheAulaPort;
import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.classroom.application.port.out.OutboxEvent;
import ec.edu.mentora.classroom.domain.Anuncio;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.platform.error.ValidationException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Publication and listing of the announcements of a classroom. */
class AnuncioServiceTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID NUEVO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
  private static final UUID EXISTENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f2");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final AccesoAula acceso = mock(AccesoAula.class);
  private final AnuncioRepository anuncios = mock(AnuncioRepository.class);
  private final IdempotenciaRepository idempotencia = mock(IdempotenciaRepository.class);
  private final EventoOutboxPort outbox = mock(EventoOutboxPort.class);
  private final EventosContenido eventos = mock(EventosContenido.class);
  private final CacheAulaPort cache = mock(CacheAulaPort.class);
  private final ClockProvider reloj = mock(ClockProvider.class);
  private final IdGenerator ids = mock(IdGenerator.class);
  private final AnuncioService servicio =
      new AnuncioService(acceso, anuncios, idempotencia, outbox, eventos, cache, reloj, ids);

  @BeforeEach
  void preparar() {
    when(reloj.clock()).thenReturn(Clock.fixed(AHORA, ZoneOffset.UTC));
    when(acceso.cargarParaEscritura(AULA, actor())).thenReturn(aula());
    when(eventos.anuncioPublicado(any(), any())).thenReturn(evento());
  }

  @Test
  void publishingANewAnnouncementSavesItEmitsOneEventAndInvalidatesTheCache() {
    when(idempotencia.reservar("clave-1", "publicar-anuncio", NUEVO)).thenReturn(Optional.empty());
    when(ids.newId()).thenReturn(NUEVO);

    ResultadoAnuncio resultado = servicio.publicar(AULA, comando(true), "clave-1", actor());

    assertThat(resultado.creado()).isTrue();
    assertThat(resultado.anuncio().id()).isEqualTo(NUEVO);
    assertThat(resultado.anuncio().autorId()).isEqualTo(DOCENTE);
    assertThat(resultado.anuncio().fijado()).isTrue();
    verify(anuncios).save(resultado.anuncio());
    verify(outbox).guardar(any());
    verify(cache).invalidarAula(TENANT, AULA);
  }

  @Test
  void aRepeatedKeyReturnsTheStoredAnnouncementWithoutASecondEvent() {
    Anuncio existente = anuncio(EXISTENTE);
    when(idempotencia.reservar("clave-1", "publicar-anuncio", NUEVO))
        .thenReturn(Optional.of(EXISTENTE));
    when(ids.newId()).thenReturn(NUEVO);
    when(anuncios.find(AULA, EXISTENTE)).thenReturn(Optional.of(existente));

    ResultadoAnuncio resultado = servicio.publicar(AULA, comando(false), "clave-1", actor());

    assertThat(resultado.creado()).isFalse();
    assertThat(resultado.anuncio()).isEqualTo(existente);
    verify(anuncios, never()).save(any());
    verify(outbox, never()).guardar(any());
    verify(cache, never()).invalidarAula(any(), any());
  }

  @Test
  void aBlankKeyIsRejected() {
    assertThatThrownBy(() -> servicio.publicar(AULA, comando(false), " ", actor()))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Idempotency-Key");
  }

  @Test
  void listingRequiresMembershipAndReturnsTheAnnouncements() {
    Anuncio existente = anuncio(EXISTENTE);
    when(acceso.cargarYExigirMiembro(AULA, actor())).thenReturn(aula());
    when(anuncios.listar(AULA)).thenReturn(List.of(existente));

    assertThat(servicio.listar(AULA, actor())).containsExactly(existente);
  }

  private static Actor actor() {
    return new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
  }

  private static PublicarAnuncioCommand comando(boolean fijado) {
    return new PublicarAnuncioCommand("Aviso", "Texto completo del aviso", fijado);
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

  private static Anuncio anuncio(UUID id) {
    return new Anuncio(id, AULA, DOCENTE, "Aviso", "Texto completo del aviso", false, AHORA, AHORA);
  }

  private static OutboxEvent evento() {
    return new OutboxEvent(
        TENANT,
        UUID.randomUUID(),
        "Anuncio",
        NUEVO,
        "AnuncioPublicado",
        TopicosAul.ANUNCIO,
        "correlacion",
        AHORA,
        Map.of("anuncioId", NUEVO));
  }
}

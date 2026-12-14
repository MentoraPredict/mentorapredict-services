package ec.edu.mentora.classroom.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.port.out.OutboxEvent;
import ec.edu.mentora.classroom.domain.ActividadHora;
import ec.edu.mentora.classroom.domain.Anuncio;
import ec.edu.mentora.classroom.domain.ContadoresActividad;
import ec.edu.mentora.classroom.domain.Unidad;
import ec.edu.mentora.platform.id.IdGenerator;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The content events name their topic and never carry content or a student identifier. */
class EventosContenidoTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID AUTOR = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final IdGenerator ids = mock(IdGenerator.class);
  private final EventosContenido eventos = new EventosContenido(ids);

  @Test
  void theUnitEventGoesToTheUnitTopicWithItsSummary() {
    when(ids.newId()).thenReturn(UUID.randomUUID());

    OutboxEvent evento = eventos.unidadPublicada(TENANT, unidad());

    assertThat(evento.tipo()).isEqualTo("UnidadPublicada");
    assertThat(evento.topico()).isEqualTo(TopicosAul.UNIDAD);
    assertThat(evento.agregadoTipo()).isEqualTo("Unidad");
    assertThat(evento.agregadoId()).isEqualTo(unidad().id());
    assertThat(evento.datos())
        .containsEntry("unidadId", unidad().id())
        .containsEntry("aulaId", AULA)
        .containsEntry("titulo", "Unidad 1")
        .containsEntry("orden", 1)
        .doesNotContainKey("descripcion");
  }

  @Test
  void theAnnouncementEventIsOnlyASummary() {
    when(ids.newId()).thenReturn(UUID.randomUUID());

    OutboxEvent evento = eventos.anuncioPublicado(TENANT, anuncio());

    assertThat(evento.tipo()).isEqualTo("AnuncioPublicado");
    assertThat(evento.topico()).isEqualTo(TopicosAul.ANUNCIO);
    assertThat(evento.agregadoTipo()).isEqualTo("Anuncio");
    assertThat(evento.agregadoId()).isEqualTo(anuncio().id());
    assertThat(evento.datos())
        .containsEntry("anuncioId", anuncio().id())
        .containsEntry("aulaId", AULA)
        .containsEntry("autorId", AUTOR)
        .containsEntry("titulo", "Aviso")
        .containsEntry("fijado", true)
        .doesNotContainKey("contenido");
  }

  @Test
  void theActivityEventCarriesCountersAndNoStudentIdentifier() {
    when(ids.newId()).thenReturn(UUID.randomUUID());

    OutboxEvent evento = eventos.actividadRegistrada(TENANT, actividad());

    assertThat(evento.tipo()).isEqualTo("ActividadRegistrada");
    assertThat(evento.topico()).isEqualTo(TopicosAul.ACTIVIDAD);
    assertThat(evento.agregadoTipo()).isEqualTo("Actividad");
    assertThat(evento.agregadoId()).isEqualTo(AULA);
    assertThat(evento.datos())
        .containsEntry("aulaId", AULA)
        .containsEntry("hora", AHORA.toString())
        .containsEntry("accesos", 5)
        .containsEntry("entregasATiempo", 2)
        .containsEntry("entregasTardias", 1)
        .containsEntry("participaciones", 3)
        .containsEntry("minutosActividad", 40)
        .doesNotContainKeys("estudianteId", "personaId", "ip", "dispositivo");
  }

  private static Unidad unidad() {
    return new Unidad(
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1"),
        AULA,
        "Unidad 1",
        "Contenido de la unidad",
        1,
        LocalDate.parse("2026-09-01"),
        LocalDate.parse("2026-09-30"),
        AHORA);
  }

  private static Anuncio anuncio() {
    return new Anuncio(
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1"),
        AULA,
        AUTOR,
        "Aviso",
        "Texto completo del aviso",
        true,
        AHORA,
        AHORA);
  }

  private static ActividadHora actividad() {
    return new ActividadHora(AULA, AHORA, new ContadoresActividad(5, 2, 1, 3, 40), AHORA, false);
  }
}

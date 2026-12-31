package ec.edu.mentora.assignment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.assignment.application.port.out.OutboxEvent;
import ec.edu.mentora.assignment.domain.Tarea;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Payload and partition key of TareaPublicada. */
@SuppressWarnings("NullAway")
class EventosTareaTest {

  private static final UUID EVENTO = UUID.fromString("0190f2b4-0000-7000-8000-000000000901");
  private static final UUID TAREA = UUID.fromString("0190f2b4-0000-7000-8000-000000000401");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final Instant VENCE = Instant.parse("2026-09-10T02:00:00Z");
  private static final Instant PUBLICADA = Instant.parse("2026-09-02T12:00:00Z");
  private static final String TITULO_PRIVADO = "Título privado del docente";
  private static final String ENUNCIADO_PRIVADO = "Enunciado completo que no sale en el evento";

  private final EventosTarea eventos = new EventosTarea(() -> EVENTO);

  @AfterEach
  void limpiar() {
    CorrelationContext.clear();
  }

  @Test
  void buildsTareaPublicadaWithReferencesAndDatesOnly() {
    CorrelationContext.set("corr-2026-0001");
    Tarea tarea = tareaPublicada();

    OutboxEvent evento = eventos.tareaPublicada(TENANT, tarea);

    assertThat(evento.id()).isEqualTo(EVENTO);
    assertThat(evento.tenantId()).isEqualTo(TENANT);
    assertThat(evento.agregadoTipo()).isEqualTo("Tarea");
    assertThat(evento.agregadoId()).isEqualTo(TAREA);
    assertThat(evento.claveParticion()).isEqualTo(AULA);
    assertThat(evento.tipo()).isEqualTo("TareaPublicada");
    assertThat(evento.topico()).isEqualTo("mp.asg.tarea.v1");
    assertThat(evento.correlationId()).isEqualTo("corr-2026-0001");
    assertThat(evento.ocurridoEn()).isEqualTo(PUBLICADA);
    assertThat(evento.datos())
        .containsOnlyKeys(
            "tareaId",
            "aulaId",
            "unidadId",
            "puntajeMaximo",
            "venceEn",
            "publicadaEn",
            "permiteEntregaTardia");
    assertThat(evento.datos())
        .containsEntry("tareaId", TAREA)
        .containsEntry("aulaId", AULA)
        .containsEntry("unidadId", UNIDAD)
        .containsEntry("puntajeMaximo", "10.50")
        .containsEntry("venceEn", VENCE.toEpochMilli())
        .containsEntry("publicadaEn", PUBLICADA.toEpochMilli())
        .containsEntry("permiteEntregaTardia", true);
    assertThat(evento.datos().toString())
        .doesNotContain(TITULO_PRIVADO)
        .doesNotContain(ENUNCIADO_PRIVADO);
  }

  @Test
  void generatesACorrelationIdWhenTheContextHasNoneAndAcceptsAMissingUnit() {
    Tarea tarea = tareaPublicada().conCambios(null, null, null, null, null, null, PUBLICADA);

    OutboxEvent evento = eventos.tareaPublicada(TENANT, tarea);

    assertThat(evento.correlationId()).isNotBlank();
    assertThat(evento.datos()).containsEntry("unidadId", UNIDAD);
    Tarea sinUnidad =
        Tarea.nuevaBorrador(
                TAREA,
                TENANT,
                AULA,
                null,
                TITULO_PRIVADO,
                ENUNCIADO_PRIVADO,
                new BigDecimal("10.50"),
                VENCE,
                true,
                DOCENTE,
                null,
                PUBLICADA)
            .publicar(DOCENTE, PUBLICADA, PUBLICADA);
    assertThat(eventos.tareaPublicada(TENANT, sinUnidad).datos()).containsEntry("unidadId", null);
  }

  @Test
  void rejectsADraftWithoutPublicationData() {
    Tarea borrador =
        Tarea.nuevaBorrador(
            TAREA,
            TENANT,
            AULA,
            UNIDAD,
            TITULO_PRIVADO,
            null,
            BigDecimal.TEN,
            VENCE,
            false,
            DOCENTE,
            null,
            PUBLICADA);

    assertThatThrownBy(() -> eventos.tareaPublicada(TENANT, borrador))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static Tarea tareaPublicada() {
    return Tarea.nuevaBorrador(
            TAREA,
            TENANT,
            AULA,
            UNIDAD,
            TITULO_PRIVADO,
            ENUNCIADO_PRIVADO,
            new BigDecimal("10.50"),
            VENCE,
            true,
            DOCENTE,
            null,
            PUBLICADA)
        .publicar(DOCENTE, PUBLICADA, PUBLICADA);
  }
}

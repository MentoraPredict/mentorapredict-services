package ec.edu.mentora.assignment.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import ec.edu.mentora.assignment.application.EventosTarea;
import ec.edu.mentora.assignment.application.port.out.OutboxEvent;
import ec.edu.mentora.assignment.domain.Tarea;
import ec.edu.mentora.assignment.infrastructure.outbox.OutboxAsgRelay.Pendiente;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Contract of the CloudEvents envelope of {@code mp.asg.tarea.v1}. */
@SuppressWarnings({"NullAway", "unchecked"})
class OutboxAsgRelayTest {

  private static final UUID EVENTO = UUID.fromString("0190f2b4-0000-7000-8000-000000000901");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID TAREA = UUID.fromString("0190f2b4-0000-7000-8000-000000000401");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final Instant VENCE = Instant.parse("2026-09-10T02:00:00Z");
  private static final Instant PUBLICADA = Instant.parse("2026-09-02T12:00:00Z");
  private static final String TITULO_PRIVADO = "Título privado del docente";
  private static final String ENUNCIADO_PRIVADO = "Enunciado completo que nunca sale en un evento";

  private final JsonMapper json = JsonMapper.builder().build();
  private final OutboxAsgRelay relay =
      new OutboxAsgRelay(mock(DSLContext.class), mock(KafkaTemplate.class), json);
  private final EventosTarea eventos = new EventosTarea(() -> EVENTO);

  @AfterEach
  void limpiar() {
    CorrelationContext.clear();
  }

  @Test
  void wrapsTareaPublicadaInACloudEventsEnvelopeWithoutTheStatement() {
    CorrelationContext.set("corr-2026-0001");
    Tarea tarea = tareaPublicada();
    OutboxEvent evento = eventos.tareaPublicada(TENANT, tarea);

    JsonNode sobre = sobre(evento);

    assertThat(sobre.path("specversion").asString()).isEqualTo("1.0");
    assertThat(sobre.path("id").asString()).isEqualTo(EVENTO.toString());
    assertThat(sobre.path("type").asString()).isEqualTo("TareaPublicada");
    assertThat(sobre.path("source").asString()).isEqualTo("urn:mentora:assignment-service");
    assertThat(sobre.path("subject").asString()).isEqualTo("Tarea/" + TAREA);
    assertThat(sobre.path("tenantid").asString()).isEqualTo(TENANT.toString());
    assertThat(sobre.path("correlationid").asString()).isEqualTo("corr-2026-0001");
    assertThat(sobre.path("time").asString()).isEqualTo(PUBLICADA.toString());
    assertThat(sobre.path("datacontenttype").asString()).isEqualTo("application/json");
    assertThat(sobre.path("data").propertyNames())
        .containsExactlyInAnyOrder(
            "tareaId",
            "aulaId",
            "unidadId",
            "puntajeMaximo",
            "venceEn",
            "publicadaEn",
            "permiteEntregaTardia");
    assertThat(sobre.path("data").path("tareaId").asString()).isEqualTo(TAREA.toString());
    assertThat(sobre.path("data").path("aulaId").asString()).isEqualTo(AULA.toString());
    assertThat(sobre.path("data").path("unidadId").asString()).isEqualTo(UNIDAD.toString());
    assertThat(sobre.path("data").path("puntajeMaximo").asString()).isEqualTo("10.50");
    assertThat(sobre.path("data").path("venceEn").asLong()).isEqualTo(VENCE.toEpochMilli());
    assertThat(sobre.path("data").path("publicadaEn").asLong()).isEqualTo(PUBLICADA.toEpochMilli());
    assertThat(sobre.path("data").path("permiteEntregaTardia").asBoolean()).isTrue();
    assertThat(sobre.toString()).doesNotContain(TITULO_PRIVADO).doesNotContain(ENUNCIADO_PRIVADO);
  }

  @Test
  void thePartitionKeyIsTheClassroomAndNotTheTenant() {
    OutboxEvent evento = eventos.tareaPublicada(TENANT, tareaPublicada());

    assertThat(evento.claveParticion()).isEqualTo(AULA);
    assertThat(evento.claveParticion()).isNotEqualTo(TENANT);
    assertThat(evento.topico()).isEqualTo(OutboxAsgRelay.TOPIC);
  }

  @Test
  void omitsTheCorrelationIdOnlyWhenTheOutboxRowHasNone() {
    OutboxEvent evento = eventos.tareaPublicada(TENANT, tareaPublicada());
    Pendiente sinCorrelacion =
        new Pendiente(
            evento.id(),
            evento.agregadoTipo(),
            evento.agregadoId(),
            evento.claveParticion(),
            evento.tipo(),
            evento.topico(),
            null,
            json.writeValueAsString(evento.datos()),
            evento.ocurridoEn());

    JsonNode sobre = json.readTree(relay.sobre(sinCorrelacion, TENANT));

    assertThat(sobre.has("correlationid")).isFalse();
    assertThat(sobre.path("type").asString()).isEqualTo("TareaPublicada");
  }

  private JsonNode sobre(OutboxEvent evento) {
    Pendiente pendiente =
        new Pendiente(
            evento.id(),
            evento.agregadoTipo(),
            evento.agregadoId(),
            evento.claveParticion(),
            evento.tipo(),
            evento.topico(),
            evento.correlationId(),
            json.writeValueAsString(evento.datos()),
            evento.ocurridoEn());
    return json.readTree(relay.sobre(pendiente, TENANT));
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

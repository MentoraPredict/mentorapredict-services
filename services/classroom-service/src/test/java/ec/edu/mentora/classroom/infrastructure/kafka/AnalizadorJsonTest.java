package ec.edu.mentora.classroom.infrastructure.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import ec.edu.mentora.classroom.application.evento.PersonaActualizada;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class AnalizadorJsonTest {

  private static final UUID EVENT = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID PERSONA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final String CORRELATION = "corr-2026-0001";

  private final AnalizadorJson analizador = new AnalizadorJson(JsonMapper.builder().build());

  @Test
  void readsTheCamelCaseEnvelopeAndThePayload() {
    String mensaje = mensaje("tenantId", "correlationId", "time");

    EventoCabecera cabecera = analizador.cabecera(mensaje);

    assertThat(cabecera.id()).isEqualTo(EVENT);
    assertThat(cabecera.tipo()).isEqualTo("EVT-PEO-PersonaActualizada");
    assertThat(cabecera.tenantId()).isEqualTo(TENANT);
    assertThat(cabecera.correlationId()).isEqualTo(CORRELATION);
    assertThat(cabecera.ocurridoEn()).isEqualTo(Instant.parse("2026-09-01T12:00:00Z"));
    assertThat(analizador.datos(mensaje, PersonaActualizada.class))
        .isEqualTo(new PersonaActualizada(PERSONA, "Ana Torres", 3));
  }

  @Test
  void acceptsTheLowerCaseCloudEventsSpelling() {
    String mensaje = mensaje("tenantid", "correlationid", "occurredAt");

    EventoCabecera cabecera = analizador.cabecera(mensaje);

    assertThat(cabecera.tenantId()).isEqualTo(TENANT);
    assertThat(cabecera.correlationId()).isEqualTo(CORRELATION);
    assertThat(cabecera.ocurridoEn()).isEqualTo(Instant.parse("2026-09-01T12:00:00Z"));
  }

  @Test
  void rejectsAnEnvelopeWithoutCorrelation() {
    String mensaje =
        "{\"id\":\""
            + EVENT
            + "\",\"type\":\"PersonaActualizada\",\"tenantId\":\""
            + TENANT
            + "\",\"time\":\"2026-09-01T12:00:00Z\",\"data\":{}}";

    assertThatThrownBy(() -> analizador.cabecera(mensaje))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("correlationId");
  }

  @Test
  void rejectsANonJsonMessage() {
    assertThatThrownBy(() -> analizador.cabecera("not-json"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("valid JSON");
  }

  private static String mensaje(String tenant, String correlation, String time) {
    return "{\"id\":\""
        + EVENT
        + "\",\"type\":\"EVT-PEO-PersonaActualizada\",\""
        + tenant
        + "\":\""
        + TENANT
        + "\",\""
        + correlation
        + "\":\""
        + CORRELATION
        + "\",\""
        + time
        + "\":\"2026-09-01T12:00:00Z\",\"data\":{\"personaId\":\""
        + PERSONA
        + "\",\"nombreVisible\":\"Ana Torres\",\"version\":3}}";
  }
}

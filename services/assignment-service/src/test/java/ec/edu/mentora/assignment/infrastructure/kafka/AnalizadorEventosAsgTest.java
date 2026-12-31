package ec.edu.mentora.assignment.infrastructure.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.assignment.infrastructure.kafka.AnalizadorEventosAsg.EventoEntrante;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The provisional JSON envelope of the consumed AUL events. */
@SuppressWarnings("NullAway") // Missing fields are the behaviour under test.
class AnalizadorEventosAsgTest {

  private static final UUID EVENT = UUID.fromString("0190f2b4-0000-7000-8000-000000000901");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final String INSTANTE = "2026-09-01T12:00:00Z";

  private final AnalizadorEventosAsg analizador =
      new AnalizadorEventosAsg(JsonMapper.builder().build());

  @Test
  void readsTheCamelCaseEnvelopeAndThePayload() {
    EventoEntrante evento = analizador.parsear(mensaje("tenantId", "time", "UnidadPublicada"));

    assertThat(evento.id()).isEqualTo(EVENT);
    assertThat(evento.tipo()).isEqualTo("UnidadPublicada");
    assertThat(evento.tenantId()).isEqualTo(TENANT);
    assertThat(evento.ocurridoEn()).isEqualTo(Instant.parse(INSTANTE));
    assertThat(evento.datos().get("unidadId").asString()).isEqualTo(UNIDAD.toString());
  }

  @Test
  void acceptsTheLowerCaseCloudEventsSpellingAndNestedTypes() {
    EventoEntrante evento =
        analizador.parsear(mensaje("tenantid", "occurredAt", "evt.UnidadPublicada"));

    assertThat(evento.tenantId()).isEqualTo(TENANT);
    assertThat(evento.ocurridoEn()).isEqualTo(Instant.parse(INSTANTE));
    assertThat(AnalizadorEventosAsg.esTipo(evento.tipo(), "UnidadPublicada")).isTrue();
    assertThat(AnalizadorEventosAsg.esTipo("ec.edu.mentora.UnidadPublicada", "UnidadPublicada"))
        .isTrue();
    assertThat(AnalizadorEventosAsg.esTipo("module-c/UnidadPublicada", "UnidadPublicada")).isTrue();
    assertThat(AnalizadorEventosAsg.esTipo("OtraCosa", "UnidadPublicada")).isFalse();
  }

  @Test
  void readsOptionalHelpersWithFallbacks() {
    JsonNode datos =
        JsonMapper.builder()
            .build()
            .readTree(
                "{\"texto\":\"valor\",\"numero\":\"42\",\"entero\":7,\"instante\":\"2026-09-02T10:00:00Z\"}");
    Instant porDefecto = Instant.parse(INSTANTE);

    assertThat(AnalizadorEventosAsg.texto(datos, "ausente", "texto")).isEqualTo("valor");
    assertThat(AnalizadorEventosAsg.texto(datos, "ausente")).isNull();
    assertThat(AnalizadorEventosAsg.textoRequerido(datos, "numero")).isEqualTo("42");
    assertThat(AnalizadorEventosAsg.largo(datos, "entero")).isEqualTo(7L);
    assertThat(AnalizadorEventosAsg.largo(datos, "ausente")).isNull();
    assertThat(AnalizadorEventosAsg.instante(datos, porDefecto, "ausente")).isEqualTo(porDefecto);
    assertThat(AnalizadorEventosAsg.instante(datos, porDefecto, "instante"))
        .isEqualTo(Instant.parse("2026-09-02T10:00:00Z"));
    assertThatThrownBy(() -> AnalizadorEventosAsg.textoRequerido(datos, "ausente"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsAnInvalidEnvelope() {
    assertThatThrownBy(
            () ->
                analizador.parsear(
                    "{\"id\":\""
                        + EVENT
                        + "\",\"type\":\"X\",\"tenantId\":\""
                        + TENANT
                        + "\",\"time\":\""
                        + INSTANTE
                        + "\"}"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> analizador.parsear("not-json"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("valid JSON");
    assertThatThrownBy(
            () ->
                analizador.parsear(
                    "{\"id\":\""
                        + EVENT
                        + "\",\"tenantId\":\""
                        + TENANT
                        + "\",\"time\":\""
                        + INSTANTE
                        + "\",\"data\":{}}"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static String mensaje(String tenant, String time, String tipo) {
    return "{\"id\":\""
        + EVENT
        + "\",\"type\":\""
        + tipo
        + "\",\""
        + tenant
        + "\":\""
        + TENANT
        + "\",\""
        + time
        + "\":\""
        + INSTANTE
        + "\",\"data\":{\"unidadId\":\""
        + UNIDAD
        + "\"}}";
  }
}

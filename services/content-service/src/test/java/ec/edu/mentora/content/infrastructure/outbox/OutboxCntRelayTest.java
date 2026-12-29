package ec.edu.mentora.content.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import ec.edu.mentora.content.application.EventosContenido;
import ec.edu.mentora.content.application.port.out.OutboxEvent;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.Cuarentena;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.domain.VersionContenido;
import ec.edu.mentora.content.infrastructure.outbox.OutboxCntRelay.Pendiente;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import java.time.Instant;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Contract of the CloudEvents envelope of {@code mp.cnt.contenido.v1}. */
@SuppressWarnings({"NullAway", "unchecked"})
class OutboxCntRelayTest {

  private static final UUID EVENTO = UUID.fromString("0190f2b4-0000-7000-8000-000000000901");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID CONTENIDO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID VERSION = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1");
  private static final UUID AUTOR = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID ARCHIVO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
  private static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:05:00Z");
  private static final String TITULO_PRIVADO = "Titulo privado del docente";
  private static final String TEXTO_PRIVADO = "Texto completo que nunca debe salir en un evento";

  private final JsonMapper json = JsonMapper.builder().build();
  private final OutboxCntRelay relay =
      new OutboxCntRelay(mock(DSLContext.class), mock(KafkaTemplate.class), json);
  private final EventosContenido eventos = new EventosContenido(() -> EVENTO);

  @AfterEach
  void limpiar() {
    CorrelationContext.clear();
  }

  @Test
  void wrapsContenidoPublicadoInACloudEventsEnvelopeWithoutContentBody() {
    CorrelationContext.set("corr-2026-0001");
    Contenido publicado = contenido(TipoContenido.TEXTO, null);
    VersionContenido version = VersionContenido.desde(VERSION, publicado, 1, AUTOR, AHORA);
    OutboxEvent evento = eventos.contenidoPublicado(TENANT, publicado, version);

    JsonNode sobre = sobre(evento);

    assertThat(sobre.path("specversion").asString()).isEqualTo("1.0");
    assertThat(sobre.path("id").asString()).isEqualTo(EVENTO.toString());
    assertThat(sobre.path("type").asString()).isEqualTo("ContenidoPublicado");
    assertThat(sobre.path("source").asString()).isEqualTo("urn:mentora:content-service");
    assertThat(sobre.path("subject").asString()).isEqualTo("Contenido/" + CONTENIDO);
    assertThat(sobre.path("tenantid").asString()).isEqualTo(TENANT.toString());
    assertThat(sobre.path("correlationid").asString()).isEqualTo("corr-2026-0001");
    assertThat(sobre.path("time").asString()).isEqualTo(AHORA.toString());
    assertThat(sobre.path("datacontenttype").asString()).isEqualTo("application/json");
    assertThat(sobre.path("data").propertyNames())
        .containsExactlyInAnyOrder(
            "contenidoId",
            "aulaId",
            "unidadId",
            "tipoContenido",
            "numeroVersion",
            "archivoId",
            "publicadoEn");
    assertThat(sobre.path("data").path("contenidoId").asString()).isEqualTo(CONTENIDO.toString());
    assertThat(sobre.path("data").path("aulaId").asString()).isEqualTo(AULA.toString());
    assertThat(sobre.path("data").path("tipoContenido").asString()).isEqualTo("TEXTO");
    assertThat(sobre.path("data").path("numeroVersion").asInt()).isEqualTo(1);
    assertThat(sobre.path("data").path("archivoId").isNull()).isTrue();
    assertThat(sobre.path("data").path("publicadoEn").asLong()).isEqualTo(AHORA.toEpochMilli());
    assertThat(sobre.toString()).doesNotContain(TITULO_PRIVADO).doesNotContain(TEXTO_PRIVADO);
  }

  @Test
  void wrapsContenidoVersionadoInACloudEventsEnvelope() {
    CorrelationContext.set("corr-2026-0002");
    Contenido publicado = contenido(TipoContenido.ARCHIVO, ARCHIVO);
    VersionContenido version = VersionContenido.desde(VERSION, publicado, 3, AUTOR, AHORA);
    OutboxEvent evento = eventos.contenidoVersionado(TENANT, publicado, version);

    JsonNode sobre = sobre(evento);

    assertThat(sobre.path("type").asString()).isEqualTo("ContenidoVersionado");
    assertThat(sobre.path("subject").asString()).isEqualTo("Contenido/" + CONTENIDO);
    assertThat(sobre.path("data").propertyNames())
        .containsExactlyInAnyOrder(
            "contenidoId", "aulaId", "numeroVersion", "archivoId", "publicadoEn");
    assertThat(sobre.path("data").path("numeroVersion").asInt()).isEqualTo(3);
    assertThat(sobre.path("data").path("archivoId").asString()).isEqualTo(ARCHIVO.toString());
    assertThat(sobre.toString()).doesNotContain(TITULO_PRIVADO);
  }

  @Test
  void wrapsContenidoEnCuarentenaInACloudEventsEnvelope() {
    CorrelationContext.set("corr-2026-0003");
    Contenido contenido = contenido(TipoContenido.ARCHIVO, ARCHIVO);
    Cuarentena cuarentena =
        new Cuarentena(EVENTO, TENANT, CONTENIDO, ARCHIVO, "INFECTADO", EVENTO, AHORA);
    OutboxEvent evento = eventos.contenidoEnCuarentena(TENANT, contenido, cuarentena);

    JsonNode sobre = sobre(evento);

    assertThat(sobre.path("type").asString()).isEqualTo("ContenidoEnCuarentena");
    assertThat(sobre.path("subject").asString()).isEqualTo("Contenido/" + CONTENIDO);
    assertThat(sobre.path("data").propertyNames())
        .containsExactlyInAnyOrder(
            "contenidoId", "aulaId", "archivoId", "motivo", "puestoEnCuarentenaEn");
    assertThat(sobre.path("data").path("motivo").asString()).isEqualTo("INFECTADO");
    assertThat(sobre.path("data").path("archivoId").asString()).isEqualTo(ARCHIVO.toString());
    assertThat(sobre.toString()).doesNotContain(TITULO_PRIVADO);
  }

  @Test
  void omitsTheCorrelationIdOnlyWhenTheOutboxRowHasNone() {
    Contenido publicado = contenido(TipoContenido.TEXTO, null);
    VersionContenido version = VersionContenido.desde(VERSION, publicado, 1, AUTOR, AHORA);
    OutboxEvent evento = eventos.contenidoPublicado(TENANT, publicado, version);
    Pendiente sinCorrelacion =
        new Pendiente(
            evento.id(),
            evento.agregadoTipo(),
            evento.agregadoId(),
            evento.tipo(),
            evento.topico(),
            null,
            json.writeValueAsString(evento.datos()),
            evento.ocurridoEn());

    JsonNode sobre = json.readTree(relay.sobre(sinCorrelacion, TENANT));

    assertThat(sobre.has("correlationid")).isFalse();
    assertThat(sobre.path("type").asString()).isEqualTo("ContenidoPublicado");
  }

  private JsonNode sobre(OutboxEvent evento) {
    Pendiente pendiente =
        new Pendiente(
            evento.id(),
            evento.agregadoTipo(),
            evento.agregadoId(),
            evento.tipo(),
            evento.topico(),
            evento.correlationId(),
            json.writeValueAsString(evento.datos()),
            evento.ocurridoEn());
    return json.readTree(relay.sobre(pendiente, TENANT));
  }

  private static Contenido contenido(TipoContenido tipo, UUID archivoId) {
    Contenido borrador =
        Contenido.nuevo(
            CONTENIDO,
            TENANT,
            AULA,
            UNIDAD,
            TITULO_PRIVADO,
            "Descripcion privada",
            tipo,
            tipo == TipoContenido.TEXTO ? TEXTO_PRIVADO : null,
            tipo == TipoContenido.ENLACE ? "https://mentora.example/privado" : null,
            tipo == TipoContenido.ARCHIVO ? archivoId : null,
            AUTOR,
            ANTES);
    return borrador.enviarARevision(ANTES).publicar(1, ANTES);
  }
}

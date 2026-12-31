package ec.edu.mentora.assignment.infrastructure.outbox;

import ec.edu.mentora.assignment.application.TopicosAsg;
import ec.edu.mentora.assignment.infrastructure.TenantSql;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jspecify.annotations.Nullable;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.databind.ObjectMapper;

/**
 * Publishes the committed events of {@code asg.outbox} to Kafka at least once.
 *
 * <p>Each tenant is visited in turn, the row is claimed with {@code for update skip locked} and the
 * publication mark is written in the same transaction. The partition key is {@code aulaId}, never
 * the tenant. The runtime envelope is JSON until the shared Module A Avro envelope (MPC-133) is
 * wired, as recorded in the contracts README.
 */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
public final class OutboxAsgRelay {

  public static final String TOPIC = TopicosAsg.TAREA;

  private static final int MAX_EVENTOS_POR_TENANT = 1_000;
  private static final int MAX_LONGITUD_ERROR = 500;
  private static final Duration ESPERA_ENVIO = Duration.ofSeconds(5);

  private static final String RECLAMAR =
      "select id, agregado_tipo, agregado_id, clave_particion, evento_tipo, topico,"
          + "       correlation_id, payload::text as payload, ocurrido_en"
          + " from asg.outbox"
          + " where tenant_id = ? and publicado_en is null"
          + " order by ocurrido_en, id"
          + " limit 1"
          + " for update skip locked";
  private static final String MARCAR_PUBLICADO =
      "update asg.outbox set publicado_en = now(), ultimo_error = null"
          + " where tenant_id = ? and id = ?";
  private static final String MARCAR_FALLO =
      "update asg.outbox set intentos = intentos + 1, ultimo_error = ?"
          + " where tenant_id = ? and id = ? and publicado_en is null";
  private static final String TENANTS =
      "select tenant_id from asg.outbox_tenant order by tenant_id";

  private final DSLContext dsl;
  private final KafkaTemplate<String, String> kafka;
  private final ObjectMapper json;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "The query service, Kafka client and mapper are injected collaborators.")
  public OutboxAsgRelay(DSLContext dsl, KafkaTemplate<String, String> kafka, ObjectMapper json) {
    this.dsl = dsl;
    this.kafka = kafka;
    this.json = json;
  }

  @Scheduled(fixedDelayString = "${mentora.events.outbox-delay-ms:1000}")
  public void publicarPendientes() {
    publicarAhora();
  }

  /** Publishes every pending event of every known tenant. */
  public int publicarAhora() {
    int publicados = 0;
    for (UUID tenantId : tenants()) {
      publicados += publicarTenant(tenantId);
    }
    return publicados;
  }

  private List<UUID> tenants() {
    return dsl.fetch(TENANTS).map(record -> record.get("tenant_id", UUID.class));
  }

  private int publicarTenant(UUID tenantId) {
    int publicados = 0;
    for (int intento = 0; intento < MAX_EVENTOS_POR_TENANT; intento++) {
      int resultado =
          TenantSql.enTransaccion(dsl, tenantId, transaction -> publicarUno(transaction, tenantId));
      if (resultado <= 0) {
        return publicados;
      }
      publicados++;
    }
    return publicados;
  }

  private int publicarUno(DSLContext transaction, UUID tenantId) {
    Optional<Pendiente> pendiente =
        transaction.fetchOptional(RECLAMAR, tenantId).map(OutboxAsgRelay::toPendiente);
    if (pendiente.isEmpty()) {
      return 0;
    }
    Pendiente evento = pendiente.get();
    try {
      kafka
          .send(evento.topico(), evento.claveParticion().toString(), sobre(evento, tenantId))
          .get(ESPERA_ENVIO.toSeconds(), TimeUnit.SECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      marcarFallo(transaction, tenantId, evento.id(), "Publication interrupted");
      return -1;
    } catch (ExecutionException | TimeoutException | RuntimeException failed) {
      marcarFallo(transaction, tenantId, evento.id(), String.valueOf(failed.getMessage()));
      return -1;
    }
    transaction.execute(MARCAR_PUBLICADO, tenantId, evento.id());
    return 1;
  }

  String sobre(Pendiente evento, UUID tenantId) {
    Map<String, Object> sobre = new LinkedHashMap<>();
    sobre.put("specversion", "1.0");
    sobre.put("id", evento.id().toString());
    sobre.put("type", evento.eventoTipo());
    sobre.put("source", "urn:mentora:assignment-service");
    sobre.put("subject", evento.agregadoTipo() + "/" + evento.agregadoId());
    sobre.put("tenantid", tenantId.toString());
    if (evento.correlationId() != null) {
      sobre.put("correlationid", evento.correlationId());
    }
    sobre.put("time", evento.ocurridoEn().toString());
    sobre.put("datacontenttype", "application/json");
    sobre.put("data", json.readTree(evento.payload()));
    return json.writeValueAsString(sobre);
  }

  private static void marcarFallo(
      DSLContext transaction, UUID tenantId, UUID eventoId, String error) {
    String detalle = error == null || error.isBlank() ? "Unknown publication error" : error;
    if (detalle.length() > MAX_LONGITUD_ERROR) {
      detalle = detalle.substring(0, MAX_LONGITUD_ERROR);
    }
    transaction.execute(MARCAR_FALLO, detalle, tenantId, eventoId);
  }

  private static Pendiente toPendiente(Record record) {
    OffsetDateTime ocurrido = record.get("ocurrido_en", OffsetDateTime.class);
    if (ocurrido == null) {
      throw new IllegalStateException("The outbox occurrence timestamp is required");
    }
    return new Pendiente(
        record.get("id", UUID.class),
        record.get("agregado_tipo", String.class),
        record.get("agregado_id", UUID.class),
        record.get("clave_particion", UUID.class),
        record.get("evento_tipo", String.class),
        record.get("topico", String.class),
        record.get("correlation_id", String.class),
        record.get("payload", String.class),
        ocurrido.toInstant());
  }

  record Pendiente(
      UUID id,
      String agregadoTipo,
      UUID agregadoId,
      UUID claveParticion,
      String eventoTipo,
      String topico,
      @Nullable String correlationId,
      String payload,
      Instant ocurridoEn) {}
}

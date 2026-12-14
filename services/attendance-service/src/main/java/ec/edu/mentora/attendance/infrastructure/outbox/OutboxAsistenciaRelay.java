package ec.edu.mentora.attendance.infrastructure.outbox;

import ec.edu.mentora.attendance.infrastructure.TenantSql;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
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
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.databind.ObjectMapper;

/**
 * Publishes the committed events of the attendance outbox.
 *
 * <p>Each tenant is visited in turn. The row is locked while it is sent and marked as published in
 * the same transaction, so two relay instances never publish the same event at once and a retry
 * keeps the identifier of the first attempt. A broker failure leaves the row pending with one more
 * attempt and stops that tenant until the next tick.
 */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
public final class OutboxAsistenciaRelay {

  private static final int MAX_EVENTOS_POR_TENANT = 1_000;
  private static final Duration ESPERA_ENVIO = Duration.ofSeconds(5);

  private static final String RECLAMAR =
      "select id, aggregate_type, aggregate_id, event_type,"
          + "       payload::text as payload, occurred_at"
          + " from outbox"
          + " where tenant_id = ? and published_at is null"
          + " order by occurred_at, id"
          + " limit 1"
          + " for update skip locked";

  private static final String MARCAR_PUBLICADO =
      "update outbox set published_at = now()" + " where tenant_id = ? and id = ?";

  private static final String MARCAR_FALLO =
      "update outbox set attempts = attempts + 1"
          + " where tenant_id = ? and id = ? and published_at is null";

  private static final String TENANTS = "select tenant_id from outbox_tenant order by tenant_id";

  private final DSLContext dsl;
  private final KafkaTemplate<String, String> kafka;
  private final ObjectMapper json;
  private final PropiedadesEventosAtt topics;
  private final OutboxMetrics metrics;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification =
          "The query service, the Kafka client and the mapper are injected collaborators.")
  public OutboxAsistenciaRelay(
      DSLContext dsl,
      KafkaTemplate<String, String> kafka,
      ObjectMapper json,
      PropiedadesEventosAtt topics,
      OutboxMetrics metrics) {
    this.dsl = dsl;
    this.kafka = kafka;
    this.json = json;
    this.topics = topics;
    this.metrics = metrics;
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
          dsl.transactionResult(
              configuration -> publicarUno(org.jooq.impl.DSL.using(configuration), tenantId));
      if (resultado <= 0) {
        return publicados;
      }
      publicados++;
    }
    return publicados;
  }

  private int publicarUno(DSLContext transaction, UUID tenantId) {
    TenantSql.enTenant(transaction, tenantId);
    Optional<Pendiente> pendiente =
        transaction.fetchOptional(RECLAMAR, tenantId).map(OutboxAsistenciaRelay::toPendiente);
    if (pendiente.isEmpty()) {
      return 0;
    }
    Pendiente evento = pendiente.get();
    try {
      kafka
          .send(
              topico(evento.aggregateType()),
              evento.aggregateId().toString(),
              sobre(evento, tenantId))
          .get(ESPERA_ENVIO.toSeconds(), TimeUnit.SECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      marcarFallo(transaction, tenantId, evento.id());
      metrics.recordFailure();
      return -1;
    } catch (ExecutionException | TimeoutException | RuntimeException failed) {
      marcarFallo(transaction, tenantId, evento.id());
      metrics.recordFailure();
      return -1;
    }
    transaction.execute(MARCAR_PUBLICADO, tenantId, evento.id());
    metrics.recordPublished();
    return 1;
  }

  private String topico(String aggregateType) {
    return "AttendanceJustification".equals(aggregateType)
        ? topics.topicoJustificacion()
        : topics.topicoAsistencia();
  }

  private String sobre(Pendiente evento, UUID tenantId) {
    Map<String, Object> sobre = new LinkedHashMap<>();
    sobre.put("specversion", "1.0");
    sobre.put("id", evento.id().toString());
    sobre.put("type", evento.eventType());
    sobre.put("source", "urn:mentora:attendance-service");
    sobre.put("subject", evento.aggregateType() + "/" + evento.aggregateId());
    sobre.put("tenantid", tenantId.toString());
    sobre.put("time", evento.occurredAt().toString());
    sobre.put("datacontenttype", "application/json");
    sobre.put("data", json.readTree(evento.payload()));
    return json.writeValueAsString(sobre);
  }

  private static void marcarFallo(DSLContext transaction, UUID tenantId, UUID eventoId) {
    transaction.execute(MARCAR_FALLO, tenantId, eventoId);
  }

  private static Pendiente toPendiente(Record record) {
    return new Pendiente(
        record.get("id", UUID.class),
        record.get("aggregate_type", String.class),
        record.get("aggregate_id", UUID.class),
        record.get("event_type", String.class),
        record.get("payload", String.class),
        record.get("occurred_at", OffsetDateTime.class).toInstant());
  }

  private record Pendiente(
      UUID id,
      String aggregateType,
      UUID aggregateId,
      String eventType,
      String payload,
      java.time.Instant occurredAt) {}
}

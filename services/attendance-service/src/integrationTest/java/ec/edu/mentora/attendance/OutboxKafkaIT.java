package ec.edu.mentora.attendance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.attendance.infrastructure.outbox.OutboxAsistenciaRelay;
import io.micrometer.core.instrument.MeterRegistry;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(
    properties = {
      "att.grpc.enabled=false",
      "mentora.events.enabled=false",
      "spring.kafka.listener.auto-startup=false"
    })
@AutoConfigureMockMvc
@ContextConfiguration(initializers = PostgresPorRoles.class)
@Import(OutboxKafkaIT.Containers.class)
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
class OutboxKafkaIT {

  private static final String ATTENDANCE_TOPIC = "mp.att.asistencia.v1";
  private static final String JUSTIFICATION_TOPIC = "mp.att.justificacion.v1";
  private static final String PENDING = "mentora.attendance.outbox.pending";
  private static final String FAILED = "mentora.attendance.outbox.failed";
  private static final String PUBLISHED = "mentora.attendance.outbox.published";
  private static final String ERRORS = "mentora.attendance.outbox.publish.errors";
  private static final Duration READ_TIMEOUT = Duration.ofSeconds(20);

  @Autowired private OutboxAsistenciaRelay relay;
  @Autowired private ControllableKafkaTemplate kafka;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private PlatformTransactionManager transactionManager;
  @Autowired private MeterRegistry metrics;
  @Autowired private KafkaAdmin kafkaAdmin;
  @Autowired private MockMvc mockMvc;

  private UUID tenant = UUID.randomUUID();

  @AfterEach
  void cleanTenant() {
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(
            ignored -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
              jdbc.update("delete from outbox where tenant_id = ?", tenant);
              jdbc.update("delete from outbox_tenant where tenant_id = ?", tenant);
            });
  }

  @Test
  void publishesPendingEventsAndExposesActuatorMetrics() throws Exception {
    tenant = UUID.randomUUID();
    double pendingBefore = gauge(PENDING);
    double failedBefore = gauge(FAILED);
    UUID justificationAggregate = UUID.randomUUID();
    UUID attendanceAggregate = UUID.randomUUID();
    Instant now = Instant.now().minusSeconds(30);
    insertEvent(
        tenant,
        UUID.randomUUID(),
        "AttendanceJustification",
        justificationAggregate,
        "JustificacionSolicitada",
        "{\"justificacionId\":\"" + justificationAggregate + "\"}",
        now);
    insertEvent(
        tenant,
        UUID.randomUUID(),
        "AttendanceRecord",
        attendanceAggregate,
        "AsistenciaRegistrada",
        "{\"registroId\":\"" + attendanceAggregate + "\"}",
        now.plusSeconds(1));
    double publishedBefore = counter(PUBLISHED);

    try (Probe probe = new Probe()) {
      assertThat(relay.publicarAhora()).isEqualTo(2);
      List<ConsumerRecord<String, String>> records = probe.read(tenant, 2);
      assertThat(records).hasSize(2);
      Map<String, String> topicByKey = new HashMap<>();
      for (ConsumerRecord<String, String> record : records) {
        topicByKey.put(record.key(), record.topic());
        assertThat(record.value()).contains("\"tenantid\":\"" + tenant + "\"");
      }
      assertThat(topicByKey)
          .containsEntry(justificationAggregate.toString(), JUSTIFICATION_TOPIC)
          .containsEntry(attendanceAggregate.toString(), ATTENDANCE_TOPIC);
    }

    assertPublishedState(publishedBefore, pendingBefore, failedBefore);
  }

  private void assertPublishedState(
      double publishedBefore, double pendingBefore, double failedBefore) throws Exception {
    assertThat(counter(PUBLISHED) - publishedBefore).isEqualTo(2);
    assertThat(pendingCount(tenant)).isZero();
    assertThat(gauge(PENDING)).isEqualTo(pendingBefore);
    assertThat(gauge(FAILED)).isEqualTo(failedBefore);
    mockMvc
        .perform(get("/actuator/metrics/" + PENDING))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value(PENDING));
  }

  @Test
  void aBrokerOutageLeavesTheEventPendingAndARetryPublishesIt() {
    tenant = UUID.randomUUID();
    double pendingBefore = gauge(PENDING);
    double failedBefore = gauge(FAILED);
    UUID eventId = UUID.randomUUID();
    UUID aggregateId = UUID.randomUUID();
    insertEvent(
        tenant,
        eventId,
        "AttendanceRecord",
        aggregateId,
        "AsistenciaRegistrada",
        "{\"registroId\":\"" + aggregateId + "\"}",
        Instant.now().minusSeconds(60));
    double errorsBefore = counter(ERRORS);

    kafka.brokerDown(true);
    assertThat(relay.publicarAhora()).isZero();

    assertThat(pendingCount(tenant)).isEqualTo(1);
    assertThat(attempts(tenant)).isEqualTo(1);
    assertThat(counter(ERRORS) - errorsBefore).isEqualTo(1);
    assertThat(gauge(PENDING)).isGreaterThanOrEqualTo(pendingBefore + 1);
    assertThat(gauge(FAILED)).isGreaterThanOrEqualTo(failedBefore + 1);

    kafka.brokerDown(false);
    try (Probe probe = new Probe()) {
      assertThat(relay.publicarAhora()).isEqualTo(1);
      assertThat(probe.read(tenant, 1)).hasSize(1);
    }

    assertThat(pendingCount(tenant)).isZero();
    assertThat(attempts(tenant)).isEqualTo(1);
    assertThat(gauge(PENDING)).isEqualTo(pendingBefore);
    assertThat(gauge(FAILED)).isEqualTo(failedBefore);
  }

  @Test
  void replayingTheRelayDoesNotPublishTheSameEventTwice() {
    tenant = UUID.randomUUID();
    UUID aggregateId = UUID.randomUUID();
    insertEvent(
        tenant,
        UUID.randomUUID(),
        "AttendanceRecord",
        aggregateId,
        "AsistenciaRegistrada",
        "{\"registroId\":\"" + aggregateId + "\"}",
        Instant.now().minusSeconds(60));
    double publishedBefore = counter(PUBLISHED);

    try (Probe probe = new Probe()) {
      assertThat(relay.publicarAhora()).isEqualTo(1);
      assertThat(relay.publicarAhora()).isZero();
      assertThat(probe.read(tenant, 1)).hasSize(1);
      assertThat(probe.readNoMore(tenant, Duration.ofSeconds(2))).isTrue();
    }

    assertThat(counter(PUBLISHED) - publishedBefore).isEqualTo(1);
  }

  @Test
  void eventsOfOneAggregateKeepTheirOrder() {
    tenant = UUID.randomUUID();
    UUID aggregateId = UUID.randomUUID();
    Instant start = Instant.now().minusSeconds(120);
    insertSessionEvent(aggregateId, "SesionCerrada", start.plusSeconds(2));
    insertSessionEvent(aggregateId, "SesionAbierta", start);
    insertSessionEvent(aggregateId, "AsistenciaRegistrada", start.plusSeconds(1));

    try (Probe probe = new Probe()) {
      assertThat(relay.publicarAhora()).isGreaterThanOrEqualTo(3);
      assertThat(publishedCount(tenant)).isEqualTo(3);
      List<ConsumerRecord<String, String>> records = probe.read(tenant, 3);
      assertThat(records).hasSize(3);
      assertThat(records).extracting(ConsumerRecord::key).containsOnly(aggregateId.toString());
      assertThat(records)
          .extracting(record -> eventType(record.value()))
          .containsExactly("SesionAbierta", "AsistenciaRegistrada", "SesionCerrada");
      assertThat(records.stream().map(ConsumerRecord::partition).distinct()).hasSize(1);
      assertThat(records).extracting(ConsumerRecord::offset).isSorted();
    }
  }

  private void insertSessionEvent(UUID aggregateId, String eventType, Instant occurredAt) {
    insertEvent(
        tenant,
        UUID.randomUUID(),
        "AttendanceSession",
        aggregateId,
        eventType,
        "{\"sesionId\":\"" + aggregateId + "\"}",
        occurredAt);
  }

  private void insertEvent(
      UUID tenantId,
      UUID eventId,
      String aggregateType,
      UUID aggregateId,
      String eventType,
      String payload,
      Instant occurredAt) {
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(
            ignored -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
              jdbc.update(
                  "insert into outbox_tenant (tenant_id) values (?) on conflict do nothing",
                  tenantId);
              jdbc.update(
                  """
                  insert into outbox
                    (tenant_id, id, aggregate_type, aggregate_id, event_type, payload, occurred_at)
                  values (?, ?, ?, ?, ?, cast(? as jsonb), cast(? as timestamptz))
                  """,
                  tenantId,
                  eventId,
                  aggregateType,
                  aggregateId,
                  eventType,
                  payload,
                  Timestamp.from(occurredAt));
            });
  }

  private long pendingCount(UUID tenantId) {
    return scalar(
        tenantId,
        "select count(*) from outbox where tenant_id = ? and published_at is null",
        tenantId);
  }

  private long publishedCount(UUID tenantId) {
    return scalar(
        tenantId,
        "select count(*) from outbox where tenant_id = ? and published_at is not null",
        tenantId);
  }

  private long attempts(UUID tenantId) {
    return scalar(
        tenantId, "select coalesce(max(attempts), 0) from outbox where tenant_id = ?", tenantId);
  }

  private long scalar(UUID tenantId, String sql, Object argument) {
    return new TransactionTemplate(transactionManager)
        .execute(
            ignored -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
              Long value = jdbc.queryForObject(sql, Long.class, argument);
              return value == null ? Long.valueOf(0) : value;
            });
  }

  private double counter(String name) {
    return metrics.get(name).counter().count();
  }

  private double gauge(String name) {
    return metrics.get(name).gauge().value();
  }

  private static String eventType(String envelope) {
    int start = envelope.indexOf("\"type\":\"") + "\"type\":\"".length();
    int end = envelope.indexOf('"', start);
    return envelope.substring(start, end);
  }

  private final class Probe implements AutoCloseable {
    private final KafkaConsumer<String, String> consumer;

    Probe() {
      Map<String, Object> properties = new HashMap<>(kafkaAdmin.getConfigurationProperties());
      properties.put(ConsumerConfig.GROUP_ID_CONFIG, "att-outbox-it-" + UUID.randomUUID());
      properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
      properties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
      properties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
      properties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
      consumer = new KafkaConsumer<>(properties);
      consumer.subscribe(List.of(ATTENDANCE_TOPIC, JUSTIFICATION_TOPIC));
    }

    List<ConsumerRecord<String, String>> read(UUID tenantId, int expected) {
      List<ConsumerRecord<String, String>> records = new ArrayList<>();
      long deadline = System.nanoTime() + READ_TIMEOUT.toNanos();
      while (records.size() < expected && System.nanoTime() < deadline) {
        collect(tenantId, records);
      }
      return records;
    }

    boolean readNoMore(UUID tenantId, Duration window) {
      List<ConsumerRecord<String, String>> records = new ArrayList<>();
      long deadline = System.nanoTime() + window.toNanos();
      while (System.nanoTime() < deadline) {
        collect(tenantId, records);
      }
      return records.isEmpty();
    }

    private void collect(UUID tenantId, List<ConsumerRecord<String, String>> records) {
      for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(250))) {
        if (record.value() != null
            && record.value().contains("\"tenantid\":\"" + tenantId + "\"")) {
          records.add(record);
        }
      }
    }

    @Override
    public void close() {
      consumer.close();
    }
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class Containers {

    @Bean
    @ServiceConnection
    KafkaContainer kafkaContainer() {
      return new KafkaContainer(DockerImageName.parse("apache/kafka:4.0.0"));
    }

    @Bean
    @Primary
    ControllableKafkaTemplate controllableKafkaTemplate(KafkaConnectionDetails connectionDetails) {
      Map<String, Object> properties = new HashMap<>();
      properties.put(
          ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
          String.join(",", connectionDetails.getBootstrapServers()));
      properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
      properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
      properties.put(ProducerConfig.ACKS_CONFIG, "all");
      return new ControllableKafkaTemplate(new DefaultKafkaProducerFactory<>(properties));
    }
  }
}

package ec.edu.mentora.aud;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ec.edu.mentora.aud.application.port.in.AnomalyUseCase;
import ec.edu.mentora.aud.application.port.in.QueryRecordsUseCase;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.infrastructure.persistence.JdbcAnomalyStore;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The service reading and writing through a real broker: the audit topic and the business topics go
 * in, the alert topic comes out. Every test uses its own institution, because the broker, the
 * database and the context are shared.
 */
@SpringBootTest
@ActiveProfiles("dev")
@ContextConfiguration(initializers = AuditKafkaIT.Containers.class)
@TestPropertySource(
    properties = {
      "mentora.events.enabled=true",
      "mentora.events.outbox-delay-ms=200",
      "mentora.audit.anomalies.gap-grace=1ms"
    })
class AuditKafkaIT {
  private static final String AUDIT_TOPIC = "mp.audit.registro.v1";
  private static final String USER_TOPIC = "mp.a.usuario.v1";
  private static final String MODULE_TOPIC = "mp.a.modulo.v1";
  private static final String INSTITUTION_TOPIC = "mp.a.institucion.v1";
  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final KafkaContainer KAFKA =
      new KafkaContainer(DockerImageName.parse("apache/kafka:4.0.0"))
          .withStartupTimeout(Duration.ofMinutes(5));

  @Autowired private QueryRecordsUseCase queries;
  @Autowired private AnomalyUseCase anomalies;
  @Autowired private JdbcTemplate jdbc;

  private final UUID tenant = UUID.randomUUID();
  private final UUID caller = UUID.randomUUID();

  /** Starts the containers before the context, which needs both addresses. */
  static final class Containers
      implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext context) {
      new AuditPostgresInitializer().initialize(context);
      if (!KAFKA.isRunning()) {
        KAFKA.start();
        createTopics();
      }
      TestPropertyValues.of("spring.kafka.bootstrap-servers=" + KAFKA.getBootstrapServers())
          .applyTo(context);
    }

    private static void createTopics() {
      List<NewTopic> topics =
          List.of(AUDIT_TOPIC, USER_TOPIC, MODULE_TOPIC, INSTITUTION_TOPIC, JdbcAnomalyStore.TOPIC)
              .stream()
              .map(name -> new NewTopic(name, 1, (short) 1))
              .toList();
      try (AdminClient admin =
          AdminClient.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
        admin.createTopics(topics).all().get(30, TimeUnit.SECONDS);
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException("Interrupted while creating the topics", interrupted);
      } catch (ExecutionException | TimeoutException e) {
        throw new IllegalStateException("The topics could not be created", e);
      }
    }
  }

  @Test
  void aDeliveryThatTheBrokerRepeatsIsStoredOnce() throws Exception {
    UUID repeated = UUID.randomUUID();
    UUID marker = UUID.randomUUID();
    UUID resource = UUID.randomUUID();

    send(AUDIT_TOPIC, key(resource), access(repeated, 1, resource));
    send(AUDIT_TOPIC, key(resource), access(repeated, 1, resource));
    send(AUDIT_TOPIC, key(resource), access(marker, 2, resource));

    // The marker goes after the repeat in the same partition, so when it is stored the repeat has
    // already been read.
    await().atMost(PATIENCE).until(() -> peopleRecords().size() >= 2);
    List<AuditRecord> stored = peopleRecords();
    assertThat(stored).extracting(record -> record.entry().id()).containsExactly(marker, repeated);
    // Each query is audited and takes a number of the chain, so the number of the marker depends
    // on how many queries ran before it arrived.
    assertThat(stored.getLast().number()).isEqualTo(1L);
    assertThat(stored.getFirst().number()).isGreaterThan(1L);
  }

  @Test
  void aMessageThatIsNotAnAuditRecordIsCountedAndDoesNotStopTheTopic() throws Exception {
    UUID resource = UUID.randomUUID();
    UUID valid = UUID.randomUUID();
    String reason = "The message is not JSON";
    long before = rejected(reason);

    send(AUDIT_TOPIC, "not-a-key", "this is not json");
    send(AUDIT_TOPIC, key(resource), access(valid, 1, resource));

    await().atMost(PATIENCE).until(() -> peopleRecords().size() == 1);
    assertThat(rejected(reason)).isGreaterThan(before);
  }

  @Test
  void aBusinessEventOfIdentityBecomesOneRecordOfChange() throws Exception {
    UUID account = UUID.randomUUID();
    UUID person = UUID.randomUUID();
    UUID event = UUID.randomUUID();
    UUID otherAccount = UUID.randomUUID();

    send(USER_TOPIC, tenant.toString(), userCreated(event, account, person));
    send(USER_TOPIC, tenant.toString(), userCreated(event, account, person));
    send(USER_TOPIC, tenant.toString(), userCreated(UUID.randomUUID(), otherAccount, person));

    await().atMost(PATIENCE).until(() -> identityRecords().size() >= 2);
    List<AuditRecord> stored = identityRecords();
    assertThat(stored).hasSize(2);
    AuditRecord first = stored.getLast();
    assertThat(first.entry().kind()).isEqualTo(RecordKind.CHANGE);
    assertThat(first.entry().resourceType()).isEqualTo("USER_ACCOUNT");
    assertThat(first.entry().resourceId()).isEqualTo(account);
    assertThat(first.entry().purpose()).isEqualTo("ACCOUNT_CREATION");
  }

  @Test
  void aGapInTheSequenceReachesTheAlertTopic() throws Exception {
    UUID resource = UUID.randomUUID();
    send(AUDIT_TOPIC, key(resource), access(UUID.randomUUID(), 1, resource));
    send(AUDIT_TOPIC, key(resource), access(UUID.randomUUID(), 2, resource));
    send(AUDIT_TOPIC, key(resource), access(UUID.randomUUID(), 5, resource));
    await().atMost(PATIENCE).until(() -> peopleRecords().size() == 3);
    Thread.sleep(50);

    anomalies.detectAll();

    String event = alertOf(tenant);
    assertThat(event).isNotNull();
    assertThat(event).contains("EVT-AUD-AccesoAnomaloDetectado").contains("SEQUENCE_GAP");
    assertThat(event).contains(tenant.toString());
    await()
        .atMost(PATIENCE)
        .untilAsserted(
            () ->
                assertThat(
                        jdbc.queryForObject(
                            "select count(*) from aud.alert_outbox where tenant_id = ?"
                                + " and published_at is not null",
                            Long.class,
                            tenant))
                    .isEqualTo(1L));
  }

  private List<AuditRecord> peopleRecords() {
    return records("people-service", null);
  }

  private List<AuditRecord> identityRecords() {
    return records("identity-service", "USER_ACCOUNT");
  }

  private List<AuditRecord> records(String producer, @Nullable String resourceType) {
    return TenantScope.enTenant(
            tenant,
            () ->
                queries.list(
                    caller,
                    new RecordFilter(null, resourceType, null, null, producer, null, null),
                    50,
                    null))
        .items();
  }

  private long rejected(String reason) {
    Long count =
        jdbc.queryForObject(
            "select count(*) from aud.rejected_message where reason = ?", Long.class, reason);
    return count == null ? 0L : count;
  }

  private String key(UUID resource) {
    return tenant + ":" + resource;
  }

  private String access(UUID eventId, long sequence, UUID resource) {
    return "{\"specversion\":\"1.0\",\"id\":\""
        + eventId
        + "\",\"type\":\"EVT-PEO-AccesoDatosPersonalesRegistrado\","
        + "\"source\":\"urn:mentora:people-service\",\"tenantid\":\""
        + tenant
        + "\",\"time\":\"2026-12-11T15:00:00Z\",\"producerseq\":\""
        + sequence
        + "\",\"data\":{\"actorType\":\"USER\",\"actorId\":\""
        + UUID.randomUUID()
        + "\",\"resourceType\":\"STUDENT\",\"resourceId\":\""
        + resource
        + "\",\"purpose\":\"READ_PROFILE\",\"result\":\"ALLOWED\"}}";
  }

  private String userCreated(UUID eventId, UUID account, UUID person) {
    return "{\"specversion\":\"1.0\",\"id\":\""
        + eventId
        + "\",\"type\":\"EVT-IDN-UsuarioCreado\",\"source\":\"urn:mentora:identity-service\","
        + "\"tenantid\":\""
        + tenant
        + "\",\"time\":\"2026-12-11T15:00:00Z\",\"data\":{\"accountId\":\""
        + account
        + "\",\"personId\":\""
        + person
        + "\"}}";
  }

  private static void send(String topic, String key, String value) throws Exception {
    DefaultKafkaProducerFactory<String, String> factory =
        new DefaultKafkaProducerFactory<>(
            Map.of(
                "bootstrap.servers", KAFKA.getBootstrapServers(),
                "key.serializer", StringSerializer.class,
                "value.serializer", StringSerializer.class));
    try {
      new KafkaTemplate<>(factory).send(topic, key, value).get(10, TimeUnit.SECONDS);
    } finally {
      factory.destroy();
    }
  }

  /** Reads the alert topic from its start until an event of the institution shows up. */
  private static @Nullable String alertOf(UUID institution) {
    Map<String, Object> config =
        Map.of(
            "bootstrap.servers",
            KAFKA.getBootstrapServers(),
            "group.id",
            "audit-it-" + UUID.randomUUID(),
            "auto.offset.reset",
            "earliest",
            "key.deserializer",
            StringDeserializer.class,
            "value.deserializer",
            StringDeserializer.class);
    long limit = System.nanoTime() + PATIENCE.toNanos();
    try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config)) {
      consumer.subscribe(List.of(JdbcAnomalyStore.TOPIC));
      while (System.nanoTime() < limit) {
        for (ConsumerRecord<String, String> message : consumer.poll(Duration.ofMillis(500))) {
          String value = message.value();
          if (value != null && value.contains(institution.toString())) {
            return value;
          }
        }
      }
    }
    return null;
  }
}

package ec.edu.mentora.tenant.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.domain.institution.InstitutionRegistered;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

/** The module events against a real Kafka broker. */
class EventsKafkaIT {
  private static final KafkaContainer BROKER =
      new KafkaContainer(DockerImageName.parse("apache/kafka:4.0.0"));
  private static final Instant AT = Instant.parse("2026-12-11T10:00:00Z");
  private static DefaultKafkaProducerFactory<String, String> producers;
  private static KafkaEventPublisher publisher;

  @BeforeAll
  static void startBroker() throws Exception {
    BROKER.start();
    try (var admin =
        AdminClient.create(Map.of("bootstrap.servers", BROKER.getBootstrapServers()))) {
      admin
          .createTopics(
              List.of(
                  new NewTopic(KafkaEventPublisher.TOPIC, 1, (short) 1),
                  new NewTopic(KafkaEventPublisher.INSTITUTION_TOPIC, 1, (short) 1)))
          .all()
          .get(30, TimeUnit.SECONDS);
    }
    producers = producerFactory(BROKER.getBootstrapServers(), 5000);
    publisher = new KafkaEventPublisher(new KafkaTemplate<>(producers));
  }

  @AfterAll
  static void stopBroker() {
    producers.destroy();
    BROKER.stop();
  }

  private static DefaultKafkaProducerFactory<String, String> producerFactory(
      String bootstrapServers, int maxBlockMs) {
    return new DefaultKafkaProducerFactory<>(
        Map.of(
            "bootstrap.servers",
            bootstrapServers,
            "key.serializer",
            StringSerializer.class,
            "value.serializer",
            StringSerializer.class,
            "acks",
            "all",
            "max.block.ms",
            maxBlockMs));
  }

  /** Reads the topic from the start with a fresh group until it has as many events as expected. */
  private static List<ConsumerRecord<String, String>> read(String key, int expected) {
    return read(KafkaEventPublisher.TOPIC, key, expected);
  }

  private static List<ConsumerRecord<String, String>> read(String topic, String key, int expected) {
    List<ConsumerRecord<String, String>> found = new ArrayList<>();
    try (var consumer =
        new KafkaConsumer<String, String>(
            Map.of(
                "bootstrap.servers",
                BROKER.getBootstrapServers(),
                "group.id",
                "tenant-test-" + UUID.randomUUID(),
                "auto.offset.reset",
                "earliest"),
            new StringDeserializer(),
            new StringDeserializer())) {
      consumer.subscribe(List.of(topic));
      long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
      while (found.size() < expected && System.nanoTime() < deadline) {
        consumer.poll(Duration.ofSeconds(2)).forEach(record -> addIfOfKey(found, record, key));
      }
    }
    return found;
  }

  private static void addIfOfKey(
      List<ConsumerRecord<String, String>> found,
      ConsumerRecord<String, String> record,
      String key) {
    if (key.equals(record.key())) {
      found.add(record);
    }
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> parse(String json) {
    return JsonMapper.builder().build().readValue(json, Map.class);
  }

  @Test
  void anActivationAndADeactivationReachTheTopicInOrderUnderTheSameKey() {
    UUID institution = UUID.randomUUID();
    ModuleSwitched off = new ModuleSwitched(UUID.randomUUID(), "MOD-05", false, AT);
    ModuleSwitched on = new ModuleSwitched(UUID.randomUUID(), "MOD-05", true, AT.plusSeconds(60));

    publisher.publish(institution, off);
    publisher.publish(institution, on);

    String key = institution + ":MOD-05";
    List<ConsumerRecord<String, String>> records = read(key, 2);
    assertThat(records).hasSize(2);
    assertThat(records).extracting(ConsumerRecord::partition).containsOnly(0);
    Map<String, Object> first = parse(records.get(0).value());
    Map<String, Object> second = parse(records.get(1).value());
    assertThat(first)
        .containsEntry("id", off.eventId().toString())
        .containsEntry("type", "EVT-TEN-ModuloDesactivado")
        .containsEntry("tenantid", institution.toString());
    assertThat(second)
        .containsEntry("id", on.eventId().toString())
        .containsEntry("type", "EVT-TEN-ModuloActivado");
  }

  @Test
  void aRegistrationReachesItsTopicKeyedByTheInstitution() {
    UUID institution = UUID.randomUUID();
    InstitutionRegistered registered =
        new InstitutionRegistered(
            UUID.randomUUID(),
            "17H00001",
            "Colegio",
            List.of("MOD-01"),
            LocalDate.of(2026, 12, 11),
            AT);

    publisher.publish(institution, registered);

    List<ConsumerRecord<String, String>> records =
        read(KafkaEventPublisher.INSTITUTION_TOPIC, institution.toString(), 1);
    assertThat(records).hasSize(1);
    Map<String, Object> envelope = parse(records.getFirst().value());
    assertThat(envelope)
        .containsEntry("id", registered.eventId().toString())
        .containsEntry("type", "EVT-TEN-InstitucionCreada");
    assertThat(envelope.get("data"))
        .isEqualTo(
            Map.of(
                "tenantId", institution.toString(),
                "amie", "17H00001",
                "nombre", "Colegio",
                "modulosContratados", List.of("MOD-01"),
                "fechaInicio", "2026-12-11"));
  }

  @Test
  void aBrokerThatDoesNotAnswerIsReportedAsUnavailable() {
    DefaultKafkaProducerFactory<String, String> unreachable = producerFactory("localhost:1", 1000);
    try {
      KafkaEventPublisher offline = new KafkaEventPublisher(new KafkaTemplate<>(unreachable));

      assertThatThrownBy(
              () ->
                  offline.publish(
                      UUID.randomUUID(), new ModuleSwitched(UUID.randomUUID(), "MOD-05", true, AT)))
          .isInstanceOf(ServiceUnavailableException.class);
    } finally {
      unreachable.destroy();
    }
  }
}

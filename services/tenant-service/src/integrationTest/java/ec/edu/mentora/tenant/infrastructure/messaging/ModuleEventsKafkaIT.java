package ec.edu.mentora.tenant.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import java.time.Duration;
import java.time.Instant;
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
class ModuleEventsKafkaIT {
  private static final KafkaContainer BROKER =
      new KafkaContainer(DockerImageName.parse("apache/kafka:4.0.0"));
  private static final Instant AT = Instant.parse("2026-12-11T10:00:00Z");
  private static DefaultKafkaProducerFactory<String, String> producers;
  private static KafkaModulePublisher publisher;

  @BeforeAll
  static void startBroker() throws Exception {
    BROKER.start();
    try (var admin =
        AdminClient.create(Map.of("bootstrap.servers", BROKER.getBootstrapServers()))) {
      admin
          .createTopics(List.of(new NewTopic(KafkaModulePublisher.TOPIC, 1, (short) 1)))
          .all()
          .get(30, TimeUnit.SECONDS);
    }
    producers = producerFactory(BROKER.getBootstrapServers(), 5000);
    publisher = new KafkaModulePublisher(new KafkaTemplate<>(producers));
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
      consumer.subscribe(List.of(KafkaModulePublisher.TOPIC));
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
  void aBrokerThatDoesNotAnswerIsReportedAsUnavailable() {
    DefaultKafkaProducerFactory<String, String> unreachable = producerFactory("localhost:1", 1000);
    try {
      KafkaModulePublisher offline = new KafkaModulePublisher(new KafkaTemplate<>(unreachable));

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

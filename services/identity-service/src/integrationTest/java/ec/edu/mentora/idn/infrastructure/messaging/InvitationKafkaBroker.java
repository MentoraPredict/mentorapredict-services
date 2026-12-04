package ec.edu.mentora.idn.infrastructure.messaging;

import java.util.Map;
import java.util.Objects;
import org.apache.kafka.common.serialization.StringSerializer;
import org.jspecify.annotations.Nullable;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

/** Kafka fixture with a real broker and producer. */
final class InvitationKafkaBroker implements AutoCloseable {
  private final KafkaContainer broker =
      new KafkaContainer(DockerImageName.parse("apache/kafka:4.0.0"));
  private @Nullable DefaultKafkaProducerFactory<String, String> producer;

  void start() throws Exception {
    broker.start();
    InvitationKafkaTopic.create(broker.getBootstrapServers());
    producer =
        new DefaultKafkaProducerFactory<>(
            Map.of(
                "bootstrap.servers", broker.getBootstrapServers(),
                "key.serializer", StringSerializer.class,
                "value.serializer", StringSerializer.class));
  }

  String bootstrapServers() {
    return broker.getBootstrapServers();
  }

  KafkaTemplate<String, String> template() {
    return new KafkaTemplate<>(Objects.requireNonNull(producer, "broker has not started"));
  }

  InvitationKafkaConsumer.Message read() {
    return InvitationKafkaConsumer.read(broker.getBootstrapServers());
  }

  @Override
  public void close() {
    var currentProducer = producer;
    if (currentProducer != null) {
      currentProducer.destroy();
    }
    broker.stop();
  }
}

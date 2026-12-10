package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.infrastructure.messaging.AccountEventConfiguration.AccountOutboxRelay;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;

/** Reads one event from a fresh consumer group. */
final class InvitationKafkaConsumer {
  private InvitationKafkaConsumer() {}

  static Message read(String bootstrapServers) {
    try (var consumer =
        new KafkaConsumer<String, String>(
            Map.of(
                "bootstrap.servers",
                bootstrapServers,
                "group.id",
                "invitation-test-" + UUID.randomUUID(),
                "auto.offset.reset",
                "earliest"),
            new StringDeserializer(),
            new StringDeserializer())) {
      consumer.subscribe(List.of(AccountOutboxRelay.TOPIC));
      var records = consumer.poll(Duration.ofSeconds(20));
      if (records.count() != 1) {
        throw new IllegalStateException(
            "Expected one invitation event, received " + records.count());
      }
      var record = records.iterator().next();
      return new Message(record.key(), record.value());
    }
  }

  record Message(String key, String value) {}
}

package ec.edu.mentora.peo;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.kafka.core.KafkaAdmin;

/** Reads the published event using an independent Kafka consumer. */
final class EventosKafkaPrueba {
  private EventosKafkaPrueba() {}

  static ConsumerRecord<String, String> leer(KafkaAdmin admin, UUID tenant) {
    return leer(admin, tenant, 1).getFirst();
  }

  static List<ConsumerRecord<String, String>> leer(KafkaAdmin admin, UUID tenant, int cantidad) {
    var properties = new HashMap<>(admin.getConfigurationProperties());
    properties.put(ConsumerConfig.GROUP_ID_CONFIG, "peo-contract-test-" + UUID.randomUUID());
    properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    try (KafkaConsumer<String, String> consumer =
        new KafkaConsumer<>(properties, new StringDeserializer(), new StringDeserializer())) {
      List<ConsumerRecord<String, String>> recibidos = new ArrayList<>();
      consumer.subscribe(List.of("mp.b.persona.v1"));
      long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
      while (System.nanoTime() < deadline) {
        for (var record : consumer.poll(Duration.ofMillis(500)).records("mp.b.persona.v1")) {
          if (tenant.toString().equals(record.key())) {
            recibidos.add(record);
            if (recibidos.size() == cantidad) {
              return List.copyOf(recibidos);
            }
          }
        }
      }
      throw new AssertionError("No se recibi? el evento Kafka del tenant " + tenant);
    }
  }
}

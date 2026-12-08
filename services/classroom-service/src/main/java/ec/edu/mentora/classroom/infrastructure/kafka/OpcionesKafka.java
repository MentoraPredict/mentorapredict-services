package ec.edu.mentora.classroom.infrastructure.kafka;

import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.springframework.boot.kafka.autoconfigure.KafkaConfigBuilder;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.stereotype.Component;

/** Builds the private consumer options of a replay, isolated from the live consumer group. */
@Component
class OpcionesKafka {

  private final KafkaProperties kafka;

  OpcionesKafka(KafkaProperties kafka) {
    this.kafka = kafka;
  }

  Map<String, Object> paraReplay() {
    Map<String, Object> opciones = KafkaConfigBuilder.of(kafka).consumer().build();
    opciones.put(ConsumerConfig.GROUP_ID_CONFIG, "aul-replay-" + UUID.randomUUID());
    opciones.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
    return opciones;
  }
}

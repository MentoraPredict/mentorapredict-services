package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.kafka.core.KafkaTemplate;

/** Sends a message and returns only when the broker has acknowledged it. */
final class ConfirmedPublication {
  private final KafkaTemplate<String, String> kafka;

  ConfirmedPublication(KafkaTemplate<String, String> kafka) {
    this.kafka = kafka;
  }

  void send(String topic, String key, String payload) {
    try {
      kafka.send(topic, key, payload).get(5, TimeUnit.SECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new ServiceUnavailableException("Account event publication interrupted", interrupted);
    } catch (ExecutionException | TimeoutException failed) {
      throw new ServiceUnavailableException("Account event could not be published", failed);
    }
  }
}

package ec.edu.mentora.attendance;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

/** KafkaTemplate that can simulate a broker outage while keeping the real broker for recovery. */
final class ControllableKafkaTemplate extends KafkaTemplate<String, String> {

  private final AtomicBoolean brokerDown = new AtomicBoolean();

  ControllableKafkaTemplate(DefaultKafkaProducerFactory<String, String> producerFactory) {
    super(producerFactory);
  }

  void brokerDown(boolean down) {
    brokerDown.set(down);
  }

  @Override
  public CompletableFuture<SendResult<String, String>> send(
      String topic, String key, @Nullable String data) {
    if (brokerDown.get()) {
      CompletableFuture<SendResult<String, String>> failed = new CompletableFuture<>();
      failed.completeExceptionally(new IllegalStateException("Simulated broker outage"));
      return failed;
    }
    return super.send(topic, key, data);
  }
}

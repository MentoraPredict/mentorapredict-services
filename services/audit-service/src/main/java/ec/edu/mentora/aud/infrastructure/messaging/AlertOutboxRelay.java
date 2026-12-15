package ec.edu.mentora.aud.infrastructure.messaging;

import ec.edu.mentora.aud.infrastructure.persistence.JdbcAnomalyStore;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Publishes the alert events that were saved with their alerts. Each one is marked only after the
 * broker acknowledged it, so a failure leaves it pending and the next run sends it again with the
 * same id: consumers deduplicate by id.
 */
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class AlertOutboxRelay {
  private static final Logger LOG = LoggerFactory.getLogger(AlertOutboxRelay.class);
  private static final int BATCH = 100;

  private final JdbcTemplate jdbc;
  private final KafkaTemplate<String, String> kafka;

  public AlertOutboxRelay(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka) {
    this.jdbc = jdbc;
    this.kafka = kafka;
  }

  /** Sends the pending events, oldest first, and returns how many it sent. */
  public int publishPending() {
    List<Pending> pending =
        jdbc.query(
            "select id, kafka_key, payload from aud.alert_outbox where published_at is null"
                + " order by occurred_at, id limit ?",
            (row, n) ->
                new Pending(
                    row.getObject("id", UUID.class),
                    row.getString("kafka_key"),
                    row.getString("payload")),
            BATCH);
    int sent = 0;
    for (Pending event : pending) {
      try {
        kafka.send(JdbcAnomalyStore.TOPIC, event.key(), event.payload()).get(5, TimeUnit.SECONDS);
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
        return sent;
      } catch (ExecutionException | TimeoutException failed) {
        LOG.warn("An alert event could not be published and stays pending: {}", event.id(), failed);
        return sent;
      }
      jdbc.update(
          "update aud.alert_outbox set published_at = clock_timestamp() where id = ?", event.id());
      sent++;
    }
    return sent;
  }

  private record Pending(UUID id, String key, String payload) {}
}

package ec.edu.mentora.aud.interfaces.events;

import ec.edu.mentora.aud.application.port.in.IngestionUseCase;
import ec.edu.mentora.aud.application.translation.BusinessEvent;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * Reads the audit topic and the business topics that have translators. A message that is not what
 * the contract says is counted and left behind; a failure of the database stops the partition and
 * is retried for as long as it takes, because dropping a record would leave a hole in the trail.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
class AuditEventListeners {
  static final String AUDIT_TOPIC = "mp.audit.registro.v1";

  @Bean
  DefaultErrorHandler auditErrorHandler() {
    ExponentialBackOff backOff = new ExponentialBackOff(1_000L, 2.0);
    backOff.setMaxInterval(30_000L);
    backOff.setMaxElapsedTime(Long.MAX_VALUE);
    return new DefaultErrorHandler(backOff);
  }

  @Bean
  @DependsOnDatabaseInitialization
  AuditTopicListener auditTopicListener(IngestionUseCase ingestion) {
    return new AuditTopicListener(ingestion);
  }

  @Bean
  @DependsOnDatabaseInitialization
  BusinessTopicListener businessTopicListener(IngestionUseCase ingestion) {
    return new BusinessTopicListener(ingestion);
  }

  /** The records that services publish, with their own sequence numbers. */
  static final class AuditTopicListener {
    private final IngestionUseCase ingestion;

    AuditTopicListener(IngestionUseCase ingestion) {
      this.ingestion = ingestion;
    }

    @KafkaListener(topics = AUDIT_TOPIC, groupId = "audit-service")
    public void onRecord(ConsumerRecord<String, String> message) {
      AuditEntry entry;
      try {
        entry = CloudEvents.auditEntry(message.key(), message.value());
      } catch (IllegalArgumentException invalid) {
        ingestion.reject(message.topic(), reason(invalid));
        return;
      }
      ingestion.ingest(entry);
    }
  }

  /** The business events that audit-service translates into records of change. */
  static final class BusinessTopicListener {
    private final IngestionUseCase ingestion;

    BusinessTopicListener(IngestionUseCase ingestion) {
      this.ingestion = ingestion;
    }

    @KafkaListener(
        topics = {"mp.a.usuario.v1", "mp.a.modulo.v1", "mp.a.institucion.v1"},
        groupId = "audit-service-business")
    public void onEvent(ConsumerRecord<String, String> message) {
      BusinessEvent event;
      try {
        event = CloudEvents.businessEvent(message.value());
      } catch (IllegalArgumentException invalid) {
        ingestion.reject(message.topic(), reason(invalid));
        return;
      }
      try {
        ingestion.ingest(event);
      } catch (IllegalArgumentException invalid) {
        // The type is one that has a translator, but its data is not what the contract says.
        ingestion.reject(message.topic(), reason(invalid));
      }
    }
  }

  private static String reason(IllegalArgumentException invalid) {
    String message = invalid.getMessage();
    return message == null ? "The message is not valid" : message;
  }
}

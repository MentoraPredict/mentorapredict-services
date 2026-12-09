package ec.edu.mentora.classroom.infrastructure.outbox;

import org.jooq.DSLContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Wires the outbox relay. The bean exists even when scheduling is disabled, so tests can drain it.
 */
@Configuration(proxyBeanMethods = false)
class EventosAulConfiguration {

  @Bean
  OutboxAulRelay outboxAulRelay(
      DSLContext dsl, KafkaTemplate<String, String> kafka, ObjectMapper json) {
    return new OutboxAulRelay(dsl, kafka, json);
  }
}

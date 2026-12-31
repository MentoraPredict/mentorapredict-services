package ec.edu.mentora.assignment.infrastructure.outbox;

import org.jooq.DSLContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.ObjectMapper;

/** Wires the ASG outbox relay; the bean exists even when scheduling is disabled for tests. */
@Configuration(proxyBeanMethods = false)
class EventosAsgConfiguration {

  @Bean
  OutboxAsgRelay outboxAsgRelay(
      DSLContext dsl, KafkaTemplate<String, String> kafka, ObjectMapper json) {
    return new OutboxAsgRelay(dsl, kafka, json);
  }
}

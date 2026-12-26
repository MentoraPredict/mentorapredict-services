package ec.edu.mentora.content.infrastructure.outbox;

import org.jooq.DSLContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.ObjectMapper;

/** Wires the CNT outbox relay; the bean exists even when scheduling is disabled for tests. */
@Configuration(proxyBeanMethods = false)
class EventosCntConfiguration {

  @Bean
  OutboxCntRelay outboxCntRelay(
      DSLContext dsl, KafkaTemplate<String, String> kafka, ObjectMapper json) {
    return new OutboxCntRelay(dsl, kafka, json);
  }
}

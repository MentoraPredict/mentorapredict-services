package ec.edu.mentora.attendance.infrastructure.outbox;

import org.jooq.DSLContext;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Wires the outbox relay. The bean exists even when scheduling is disabled, so tests can drain it.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropiedadesEventosAtt.class)
class EventosAsistenciaConfiguration {

  @Bean
  @SuppressWarnings("checkstyle:ParameterNumber")
  OutboxAsistenciaRelay outboxAsistenciaRelay(
      DSLContext dsl,
      KafkaTemplate<String, String> kafka,
      ObjectMapper json,
      PropiedadesEventosAtt topics,
      OutboxMetrics metrics) {
    return new OutboxAsistenciaRelay(dsl, kafka, json, topics, metrics);
  }
}

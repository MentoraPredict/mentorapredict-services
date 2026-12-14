package ec.edu.mentora.aca.infrastructure.outbox;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "aca.events.relay-enabled", havingValue = "true")
class ConfiguracionRelayAcademico {
  record Salida(ObjectMapper json, String topic) {}

  @Bean
  Salida salidaRelayAcademico(ObjectMapper json, @Value("${aca.events.topic}") String topic) {
    if (topic.isBlank()) {
      throw new IllegalArgumentException("A candidate topic is required");
    }
    return new Salida(json, topic);
  }
}

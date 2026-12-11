package ec.edu.mentora.tenant.infrastructure.messaging;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.in.PublishModuleEventsUseCase;
import ec.edu.mentora.tenant.application.port.out.ModuleEventPublisherPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Wires the publication of module events. The publisher always exists, so the use case can be
 * assembled; the loop that sends the pending events only runs with {@code
 * mentora.events.enabled=true}, and without it the events wait in the outbox.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class ModuleEventConfiguration {

  @Bean
  ModuleEventPublisherPort moduleEventPublisher(KafkaTemplate<String, String> kafka) {
    return new KafkaModulePublisher(kafka);
  }

  @Bean
  @ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
  @DependsOnDatabaseInitialization
  ModuleEventRelay moduleEventRelay(PublishModuleEventsUseCase publish) {
    return new ModuleEventRelay(publish);
  }

  /**
   * Repeats the publication. While the institution is not installed or the broker does not answer
   * it fails at every turn, which is expected: it is logged as a warning without a stack trace and
   * the events stay pending.
   */
  static final class ModuleEventRelay {
    private static final Logger LOG = LoggerFactory.getLogger(ModuleEventRelay.class);

    private final PublishModuleEventsUseCase publish;

    ModuleEventRelay(PublishModuleEventsUseCase publish) {
      this.publish = publish;
    }

    @Scheduled(fixedDelayString = "${mentora.events.outbox-delay-ms:1000}")
    public void publishPending() {
      try {
        publish.publishPending();
      } catch (ServiceUnavailableException unavailable) {
        LOG.warn("Module events not published: {}", unavailable.getMessage());
      }
    }
  }
}

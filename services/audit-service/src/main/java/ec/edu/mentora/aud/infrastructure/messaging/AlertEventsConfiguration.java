package ec.edu.mentora.aud.infrastructure.messaging;

import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Publishes the saved alert events while events are turned on. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
@EnableScheduling
class AlertEventsConfiguration {
  private static final Logger LOG = LoggerFactory.getLogger(AlertEventsConfiguration.class);

  @Bean
  @DependsOnDatabaseInitialization
  AlertRelayJob alertRelayJob(DataSource dataSource, KafkaTemplate<String, String> kafka) {
    return new AlertRelayJob(new AlertOutboxRelay(new JdbcTemplate(dataSource), kafka));
  }

  /** Runs the relay on a schedule. */
  static final class AlertRelayJob {
    private final AlertOutboxRelay relay;

    AlertRelayJob(AlertOutboxRelay relay) {
      this.relay = relay;
    }

    @Scheduled(fixedDelayString = "${mentora.events.outbox-delay-ms:1000}")
    public void publish() {
      try {
        relay.publishPending();
      } catch (RuntimeException failure) {
        LOG.error("Publishing the alert events failed", failure);
      }
    }
  }
}

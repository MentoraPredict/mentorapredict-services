package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.infrastructure.persistence.InstitutionJdbc;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.notices.enabled", havingValue = "true")
@EnableScheduling
class InvitationNoticeConfiguration {
  /**
   * Declared when the connection opens. The n8n flow declares it too, so both must give the same
   * arguments: durable, quorum and nothing else.
   */
  @Bean
  Queue invitationNoticeQueue() {
    return QueueBuilder.durable(InvitationNoticeRelay.QUEUE).quorum().build();
  }

  @Bean
  @DependsOnDatabaseInitialization
  InvitationNoticeRelay invitationNoticeRelay(
      InstitutionJdbc db, RabbitTemplate rabbit, ReadInstallationUseCase installation) {
    return new InvitationNoticeRelay(
        new JdbcAccountOutbox(db), rabbit, installation.institutionId());
  }
}

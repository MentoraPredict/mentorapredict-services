package ec.edu.mentora.idn.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.infrastructure.persistence.InvitationDatabase;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

/** Delivers invitation notices with PostgreSQL and RabbitMQ, the versions of compose.yml. */
class InvitationNoticeOutboxIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();
  private static final GenericContainer<?> RABBITMQ =
      new GenericContainer<>(DockerImageName.parse("rabbitmq:4.4.1-management-alpine"))
          .withExposedPorts(5672)
          .withEnv("RABBITMQ_DEFAULT_USER", "mentora")
          .withEnv("RABBITMQ_DEFAULT_PASS", "mentora")
          .waitingFor(Wait.forLogMessage(".*Server startup complete.*\\n", 1));

  @BeforeAll
  static void startContainers() {
    DATABASE.start();
    RABBITMQ.start();
  }

  @AfterAll
  static void stopContainers() {
    RABBITMQ.stop();
    DATABASE.close();
  }

  @Test
  void theInvitationsThatExistedAreNotNoticed() {
    try (var database = new InvitationDatabase()) {
      database.startAt("28");
      var db = database.jdbc();
      var tenant = UUID.randomUUID();
      database.seed(db, tenant, UUID.randomUUID(), UUID.randomUUID());
      database.migrateTo("latest");

      TenantContext.set(tenant);
      try {
        assertThat(new JdbcAccountOutbox(db).deliverInvitationNotice(tenant, event -> {}))
            .isFalse();
      } finally {
        TenantContext.clear();
      }
    }
  }

  @Test
  void keepsTheNoticePendingUntilAQueueTakesIt() {
    var db = DATABASE.jdbc();
    var tenant = UUID.randomUUID();
    var person = UUID.randomUUID();
    DATABASE.seed(db, tenant, person, UUID.randomUUID());
    var connections =
        new CachingConnectionFactory(RABBITMQ.getHost(), RABBITMQ.getMappedPort(5672));
    connections.setUsername("mentora");
    connections.setPassword("mentora");
    connections.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
    connections.setPublisherReturns(true);
    try {
      var rabbit = new RabbitTemplate(connections);
      rabbit.setMandatory(true);
      var relay = new InvitationNoticeRelay(new JdbcAccountOutbox(db), rabbit, tenant);

      // No queue yet: the broker returns the message.
      assertThatThrownBy(relay::publishPending).isInstanceOf(ServiceUnavailableException.class);

      new RabbitAdmin(connections)
          .declareQueue(new InvitationNoticeConfiguration().invitationNoticeQueue());
      relay.publishPending();
      // Already sent: nothing else is queued.
      relay.publishPending();

      var message = Objects.requireNonNull(rabbit.receive(InvitationNoticeRelay.QUEUE, 5000));
      var notice = JsonMapper.builder().build().readTree(message.getBody());
      assertThat(notice.path("type").asString()).isEqualTo("invitation-notice");
      assertThat(notice.path("eventId").asString())
          .isEqualTo(DATABASE.eventId(db, tenant, person).toString());
      assertThat(notice.path("institutionId").asString()).isEqualTo(tenant.toString());
      assertThat(rabbit.receive(InvitationNoticeRelay.QUEUE, 1000)).isNull();
      // The notice does not count as the publication of the event to Kafka.
      assertThat(DATABASE.published(db, tenant, person)).isFalse();
    } finally {
      connections.destroy();
    }
  }
}

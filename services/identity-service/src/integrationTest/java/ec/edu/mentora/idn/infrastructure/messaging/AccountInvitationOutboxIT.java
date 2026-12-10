package ec.edu.mentora.idn.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.infrastructure.persistence.InvitationDatabase;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.json.JsonMapper;
import ec.edu.mentora.idn.infrastructure.messaging.AccountEventConfiguration.AccountOutboxRelay;

/** Verifies invitation publication and retries with PostgreSQL and Kafka. */
class AccountInvitationOutboxIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @Test
  @SuppressWarnings("unchecked")
  void retriesWithTheSameEventIdAndMarksOnlyAfterAcknowledgement() {
    var db = DATABASE.jdbc();
    var tenant = UUID.randomUUID();
    var person = UUID.randomUUID();
    DATABASE.seed(db, tenant, person, UUID.randomUUID());
    KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    CompletableFuture<SendResult<String, String>> failed =
        CompletableFuture.failedFuture(new IllegalStateException("broker unavailable"));
    CompletableFuture<SendResult<String, String>> delivered =
        CompletableFuture.completedFuture(null);
    when(kafka.send(anyString(), anyString(), anyString())).thenReturn(failed, delivered);
    var relay = new AccountOutboxRelay(new JdbcAccountOutbox(db), kafka, tenant);

    assertThatThrownBy(relay::publishPending).isInstanceOf(ServiceUnavailableException.class);
    assertThat(DATABASE.published(db, tenant, person)).isFalse();
    relay.publishPending();
    assertThat(DATABASE.published(db, tenant, person)).isTrue();
    var messages = ArgumentCaptor.forClass(String.class);
    verify(kafka, times(2)).send(anyString(), anyString(), messages.capture());
    assertThat(messages.getAllValues()).hasSize(2);
    assertThat(messages.getAllValues().get(0)).isEqualTo(messages.getAllValues().get(1));
    assertThat(messages.getValue()).contains("EVT-IDN-InvitacionSolicitada");
  }

  @Test
  void publishesInvitationToKafka() throws Exception {
    var db = DATABASE.jdbc();
    var tenant = UUID.randomUUID();
    var person = UUID.randomUUID();
    var account = UUID.randomUUID();
    DATABASE.seed(db, tenant, person, account);
    try (var broker = new InvitationKafkaBroker()) {
      broker.start();
      new AccountOutboxRelay(new JdbcAccountOutbox(db), broker.template(), tenant).publishPending();
      var message = broker.read();
      var event = JsonMapper.builder().build().readTree(message.value());
      assertThat(message.key()).isEqualTo(tenant + ":" + person);
      assertThat(event.path("specversion").stringValue()).isEqualTo("1.0");
      assertThat(event.path("id").stringValue())
          .isEqualTo(DATABASE.eventId(db, tenant, person).toString());
      assertThat(event.path("type").stringValue()).isEqualTo("EVT-IDN-InvitacionSolicitada");
      assertThat(event.path("source").stringValue()).isEqualTo("urn:mentora:identity-service");
      assertThat(event.path("tenantid").stringValue()).isEqualTo(tenant.toString());
      assertThat(Instant.parse(event.path("time").stringValue())).isNotNull();
      assertThat(event.path("data").path("personId").stringValue()).isEqualTo(person.toString());
      assertThat(event.path("data").path("accountId").stringValue()).isEqualTo(account.toString());
      assertThat(event.path("data").has("email")).isFalse();
      assertThat(event.path("data").has("activationLink")).isFalse();
      assertThat(DATABASE.published(db, tenant, person)).isTrue();
    }
  }
}

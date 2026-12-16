package ec.edu.mentora.idn.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox.OutboxEvent;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.json.JsonMapper;

/** What goes to the queue of invitation notices, and when it counts as sent. */
class InvitationNoticeRelayTest {
  private static final UUID INSTITUTION = UUID.randomUUID();
  private static final OutboxEvent EVENT =
      new OutboxEvent(
          UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "2026-12-16T10:00:00Z");

  private final JdbcAccountOutbox outbox = mock(JdbcAccountOutbox.class);
  private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
  private final InvitationNoticeRelay relay =
      new InvitationNoticeRelay(outbox, rabbit, INSTITUTION);

  @Test
  void queuesTheNoticeWithoutPersonalData() {
    pendingInvitation();
    broker(correlation -> confirm(correlation, true));

    relay.publishPending();

    ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);
    verify(rabbit)
        .send(eq(""), eq("q.itg.avisar-invitacion"), message.capture(), any(CorrelationData.class));
    var notice = JsonMapper.builder().build().readTree(message.getValue().getBody());
    assertThat(notice.size()).isEqualTo(4);
    assertThat(notice.path("type").asString()).isEqualTo("invitation-notice");
    assertThat(notice.path("eventId").asString()).isEqualTo(EVENT.eventId().toString());
    assertThat(notice.path("institutionId").asString()).isEqualTo(INSTITUTION.toString());
    assertThat(notice.path("occurredAt").asString()).isEqualTo(EVENT.occurredAt());
  }

  @Test
  void aRefusedNoticeFails() {
    pendingInvitation();
    broker(correlation -> confirm(correlation, false));

    assertThatThrownBy(relay::publishPending).isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void aNoticeNoQueueTakesFails() {
    pendingInvitation();
    broker(
        correlation -> {
          correlation.setReturned(mock(ReturnedMessage.class));
          confirm(correlation, true);
        });

    assertThatThrownBy(relay::publishPending).isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void anUnreachableBrokerIsRetriedOnTheNextTurn() {
    pendingInvitation();
    broker(
        correlation -> {
          throw new AmqpException("broker unavailable");
        });

    assertThatThrownBy(relay::publishPending).isInstanceOf(ServiceUnavailableException.class);
    assertThatCode(relay::publishOnSchedule).doesNotThrowAnyException();
  }

  @Test
  void aTurnIsSkippedWhileTheOneBeforeStillRuns() {
    pendingInvitation();
    broker(
        correlation -> {
          relay.publishOnSchedule();
          confirm(correlation, true);
        });

    relay.publishOnSchedule();

    verify(rabbit)
        .send(any(String.class), any(String.class), any(Message.class), any(CorrelationData.class));
  }

  private void pendingInvitation() {
    doAnswer(
            call -> {
              Consumer<OutboxEvent> delivery = call.getArgument(1);
              delivery.accept(EVENT);
              return true;
            })
        .when(outbox)
        .deliverInvitationNotice(eq(INSTITUTION), any());
  }

  /** What the broker does with each message it is sent. */
  private void broker(Consumer<CorrelationData> answer) {
    doAnswer(
            call -> {
              answer.accept(call.getArgument(3));
              return null;
            })
        .when(rabbit)
        .send(any(String.class), any(String.class), any(Message.class), any(CorrelationData.class));
  }

  private static void confirm(CorrelationData correlation, boolean acknowledged) {
    correlation.getFuture().complete(new CorrelationData.Confirm(acknowledged, null));
  }
}

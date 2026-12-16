package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox.OutboxEvent;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.databind.json.JsonMapper;

/**
 * Queues in RabbitMQ the internal notice of each account invitation, which names no person. A
 * notice stays pending until the broker confirms it, so a consumer may receive it twice.
 */
final class InvitationNoticeRelay {
  static final String QUEUE = "q.itg.avisar-invitacion";
  private static final Logger LOG = LoggerFactory.getLogger(InvitationNoticeRelay.class);
  private final JdbcAccountOutbox outbox;
  private final RabbitTemplate rabbit;
  private final UUID institutionId;
  private final JsonMapper json = JsonMapper.builder().build();
  private final AtomicBoolean running = new AtomicBoolean();
  private boolean failing;

  InvitationNoticeRelay(JdbcAccountOutbox outbox, RabbitTemplate rabbit, UUID institutionId) {
    this.outbox = outbox;
    this.rabbit = rabbit;
    this.institutionId = institutionId;
  }

  /**
   * At a fixed rate, which gives each turn its own thread: with a fixed delay, a broker that does
   * not answer would hold back the other scheduled tasks, such as the publication of revocations. A
   * turn is skipped while the one before is still running. A failure is retried on a later turn, so
   * it is written once until queueing works again.
   */
  @Scheduled(fixedRateString = "${mentora.notices.interval-ms:1000}")
  public void publishOnSchedule() {
    if (!running.compareAndSet(false, true)) {
      return;
    }
    try {
      publishPending();
      if (failing) {
        failing = false;
        LOG.info("Invitation notices are queued again: queue={}", QUEUE);
      }
    } catch (ServiceUnavailableException unavailable) {
      if (!failing) {
        failing = true;
        LOG.error(
            "Invitation notices not queued, retrying: queue={} reason={}",
            QUEUE,
            unavailable.getMessage(),
            unavailable);
      }
    } finally {
      running.set(false);
    }
  }

  public void publishPending() {
    TenantContext.set(institutionId);
    try {
      outbox.deliverInvitationNotice(institutionId, this::send);
    } finally {
      TenantContext.clear();
    }
  }

  /** Returns only when the broker has confirmed that the notice is in the queue. */
  private void send(OutboxEvent event) {
    Map<String, Object> notice = new LinkedHashMap<>();
    notice.put("type", "invitation-notice");
    notice.put("eventId", event.eventId());
    notice.put("institutionId", institutionId);
    notice.put("occurredAt", event.occurredAt());
    MessageProperties properties = new MessageProperties();
    properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
    properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
    properties.setMessageId(event.eventId().toString());
    CorrelationData correlation = new CorrelationData(event.eventId().toString());
    try {
      // The default exchange routes to the queue of that name.
      rabbit.send("", QUEUE, new Message(json.writeValueAsBytes(notice), properties), correlation);
      CorrelationData.Confirm confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
      if (!confirm.ack()) {
        throw new ServiceUnavailableException(
            "RabbitMQ refused the invitation notice: " + confirm.reason());
      }
      // A message no queue takes is confirmed too, and comes back before the confirmation.
      if (correlation.getReturned() != null) {
        throw new ServiceUnavailableException("RabbitMQ found no queue for the invitation notice");
      }
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new ServiceUnavailableException(
          "Invitation notice publication interrupted", interrupted);
    } catch (ExecutionException | TimeoutException | AmqpException failed) {
      throw new ServiceUnavailableException("Invitation notice could not be queued", failed);
    }
  }
}
